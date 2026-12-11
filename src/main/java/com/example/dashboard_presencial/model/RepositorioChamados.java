package com.example.dashboard_presencial.model;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;

/**
 * Fonte de dados: planilha Excel de chamados pendentes.
 *
 * <p>A planilha pode ser substituída a qualquer momento na pasta configurada
 * (por padrão {@code data}, ao lado do executável). O arquivo é relido sozinho
 * quando muda no disco e também por varredura periódica, então o painel se
 * atualiza sem reiniciar e sem ninguém colar dados no sistema.</p>
 */
@Repository
public class RepositorioChamados {

    private static final Logger log = LoggerFactory.getLogger(RepositorioChamados.class);
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    /** Pasta onde a planilha chega. */
    private final Path pasta;
    /** Padrão de nome aceito dentro da pasta, ex.: {@code *.xlsx}. */
    private final String padrao;
    /** Caminho explícito opcional; quando existe, tem prioridade sobre a pasta. */
    private final Path arquivoFixo;

    private List<Chamado> cache = Collections.emptyList();
    private long assinatura = Long.MIN_VALUE;
    private String assinaturaCaminho = "";
    private Path caminho;
    private LocalDateTime lidoEm;
    private String erro;

    public RepositorioChamados(
            @Value("${painel.planilha:data/Pendentes_Montreal.xlsx}") String planilha,
            @Value("${painel.pasta:data}") String pasta,
            @Value("${painel.padrao:*.xlsx}") String padrao) {
        Path base = pastaBase();
        this.arquivoFixo = resolver(base, planilha);
        this.pasta = resolver(base, pasta);
        this.padrao = padrao == null || padrao.isBlank() ? "*.xlsx" : padrao;
        log.info("Pasta da planilha: {} (padrão {})", this.pasta, this.padrao);
    }

    /**
     * Pasta de referência dos caminhos relativos: a pasta do jar quando roda
     * empacotado, senão a pasta de trabalho.
     */
    private static Path pastaBase() {
        try {
            URL local = RepositorioChamados.class.getProtectionDomain().getCodeSource().getLocation();
            Path caminhoCodigo = Paths.get(local.toURI());
            if (Files.isRegularFile(caminhoCodigo)) {
                return caminhoCodigo.getParent();
            }
        } catch (Exception ignorado) {
            // fora do jar: usa a pasta de trabalho
        }
        return Paths.get("").toAbsolutePath();
    }

    private static Path resolver(Path base, String valor) {
        Path caminho = Paths.get(valor);
        return (caminho.isAbsolute() ? caminho : base.resolve(caminho)).normalize();
    }

    // -- descoberta do arquivo ----------------------------------------------

    /** Arquivo em uso: o mais recente entre o caminho explícito e os arquivos da pasta. */
    private Path localizar() {
        List<Path> candidatos = new ArrayList<>();
        if (arquivoFixo != null && Files.isRegularFile(arquivoFixo)) {
            candidatos.add(arquivoFixo);
        }
        if (Files.isDirectory(pasta)) {
            try (Stream<Path> arquivos = Files.list(pasta)) {
                arquivos.filter(Files::isRegularFile)
                        .filter(p -> casaPadrao(p.getFileName().toString()))
                        .forEach(candidatos::add);
            } catch (IOException e) {
                log.warn("Não foi possível listar a pasta {}", pasta, e);
            }
        }
        return candidatos.stream()
                .max(Comparator.comparingLong(RepositorioChamados::modificadoEm))
                .orElse(null);
    }

    private boolean casaPadrao(String nome) {
        String regex = padrao.replace(".", "\\.").replace("*", ".*").replace("?", ".");
        return nome.toLowerCase().matches(regex.toLowerCase());
    }

    private static long modificadoEm(Path arquivo) {
        try {
            return Files.getLastModifiedTime(arquivo).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    private long assinaturaArquivo(Path arquivo) {
        if (arquivo == null || !Files.isRegularFile(arquivo)) {
            return Long.MIN_VALUE;
        }
        try {
            return Files.getLastModifiedTime(arquivo).toMillis() * 1_000L + Files.size(arquivo);
        } catch (IOException e) {
            return Long.MIN_VALUE;
        }
    }

    // -- leitura ------------------------------------------------------------

    /** Varredura periódica: mantém o painel atualizado mesmo sem requisições. */
    @Scheduled(fixedDelayString = "${painel.intervalo_leitura:20000}", initialDelayString = "5000")
    public void varrer() {
        atualizar();
    }

    private synchronized void atualizar() {
        Path encontrado = localizar();
        long atual = assinaturaArquivo(encontrado);
        String chave = encontrado == null ? "" : encontrado.toString();

        if (atual == assinatura && chave.equals(assinaturaCaminho) && !cache.isEmpty()) {
            return;
        }

        caminho = encontrado;
        assinatura = atual;
        assinaturaCaminho = chave;

        if (encontrado == null) {
            erro = "Planilha não encontrada em " + pasta + " (padrão " + padrao + ")";
            cache = Collections.emptyList();
            log.warn(erro);
            return;
        }

        // A planilha pode estar sendo copiada: tenta algumas vezes antes de desistir.
        for (int tentativa = 1; tentativa <= 3; tentativa++) {
            try (InputStream entrada = Files.newInputStream(encontrado)) {
                List<Chamado> chamados = ler(entrada);
                cache = chamados;
                lidoEm = LocalDateTime.now();
                erro = null;
                log.info("Planilha carregada: {} chamados de {}", chamados.size(), encontrado.getFileName());
                return;
            } catch (Exception e) {
                if (tentativa == 3) {
                    erro = "Falha ao ler a planilha: " + e.getMessage();
                    log.warn("Falha ao ler a planilha {}", encontrado, e);
                    return;
                }
                try {
                    Thread.sleep(400L * tentativa);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private List<Chamado> ler(InputStream entrada) throws IOException {
        DataFormatter formatador = new DataFormatter();
        List<Chamado> chamados = new ArrayList<>();
        Set<String> vistos = new LinkedHashSet<>();

        try (Workbook pasta = new XSSFWorkbook(entrada)) {
            Sheet aba = pasta.getSheetAt(0);
            for (int i = Chamado.LINHA_INICIAL - 1; i <= aba.getLastRowNum(); i++) {
                Row linha = aba.getRow(i);
                if (linha == null) {
                    continue;
                }
                Object[] valores = extrair(linha, formatador);
                if (valores.length <= Chamado.COL_WO || valores[Chamado.COL_WO] == null) {
                    continue;
                }
                Chamado chamado = Chamado.fromRow(valores);
                if (chamado.wo().isBlank() || !vistos.add(chamado.wo())) {
                    continue;
                }
                // Este painel atende somente o grupo de tecnico presencial.
                if (!chamado.modalidade().startsWith("PRESENCIAL")) {
                    continue;
                }
                chamados.add(chamado);
            }
        }
        return chamados;
    }

    private Object[] extrair(Row linha, DataFormatter formatador) {
        int colunas = Math.max(linha.getLastCellNum(), 0);
        Object[] valores = new Object[colunas];
        for (int c = 0; c < colunas; c++) {
            Cell celula = linha.getCell(c);
            if (celula == null) {
                continue;
            }
            switch (celula.getCellType()) {
                case NUMERIC:
                    if (DateUtil.isCellDateFormatted(celula)) {
                        valores[c] = celula.getLocalDateTimeCellValue();
                    } else {
                        valores[c] = formatador.formatCellValue(celula);
                    }
                    break;
                case STRING:
                    valores[c] = celula.getStringCellValue();
                    break;
                case BOOLEAN:
                    valores[c] = String.valueOf(celula.getBooleanCellValue());
                    break;
                case FORMULA:
                    valores[c] = formatador.formatCellValue(celula);
                    break;
                default:
                    valores[c] = null;
            }
        }
        return valores;
    }

    // -- API ----------------------------------------------------------------

    public List<Chamado> todos() {
        atualizar();
        return List.copyOf(cache);
    }

    public Map<String, Object> meta() {
        atualizar();
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("arquivo", caminho == null || caminho.getFileName() == null ? "" : caminho.getFileName().toString());
        meta.put("caminho", caminho == null ? "" : caminho.toString());
        meta.put("pasta", pasta.toString());
        meta.put("padrao", padrao);
        meta.put("total", cache.size());
        meta.put("lido_em", lidoEm == null ? null : lidoEm.format(ISO));
        meta.put("erro", erro);
        return meta;
    }
}
