package com.example.dashboard_presencial.model;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

/**
 * Dados de OS digitados no proprio painel e guardados em arquivo local.
 *
 * <p>A planilha continua sendo a fonte dos chamados: quando um chamado sai da
 * planilha (resolvido), ele desaparece do painel na proxima leitura, mesmo que
 * ainda exista um registro de OS aqui. O registro fica guardado apenas como
 * historico e nao ressuscita o chamado.</p>
 */
@Repository
public class RepositorioOs {

    private static final Logger log = LoggerFactory.getLogger(RepositorioOs.class);
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final Path arquivo;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Map<String, String>> cache = new ConcurrentHashMap<>();

    public RepositorioOs(@Value("${painel.os:data/os.json}") String caminho) {
        this.arquivo = resolver(caminho);
        carregar();
        log.info("Registro de OS em {}", arquivo);
    }

    private static Path resolver(String valor) {
        Path caminho = Paths.get(valor);
        if (caminho.isAbsolute()) {
            return caminho.normalize();
        }
        try {
            Path codigo = Paths.get(RepositorioOs.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI());
            if (Files.isRegularFile(codigo)) {
                return codigo.getParent().resolve(caminho).normalize();
            }
        } catch (Exception ignorado) {
            // fora do jar: usa a pasta de trabalho
        }
        return caminho.toAbsolutePath().normalize();
    }

    private synchronized void carregar() {
        if (!Files.isRegularFile(arquivo)) {
            return;
        }
        try {
            Map<String, Map<String, String>> lido = mapper.readValue(
                    Files.readAllBytes(arquivo),
                    new TypeReference<Map<String, Map<String, String>>>() { });
            cache.clear();
            cache.putAll(lido);
        } catch (Exception e) {
            log.warn("Nao foi possivel ler {}: {}", arquivo, e.getMessage());
        }
    }

    private synchronized void gravar() {
        try {
            Files.createDirectories(arquivo.getParent());
            Map<String, Map<String, String>> ordenado = new LinkedHashMap<>(cache);
            mapper.writerWithDefaultPrettyPrinter().writeValue(arquivo.toFile(), ordenado);
        } catch (IOException e) {
            log.warn("Nao foi possivel gravar {}: {}", arquivo, e.getMessage());
        }
    }

    /** Grava ou atualiza a OS de um chamado. */
    public synchronized Map<String, String> salvar(String wo, String os, String dataAgendamento,
                                                   String horaAgendamento, String tecnico) {
        return salvar(wo, os, dataAgendamento, horaAgendamento, tecnico, "", "", "");
    }

    /**
     * Grava o controle presencial do chamado. Datas de encaminhamento e de
     * registro da OS sao geradas aqui, no servidor, na primeira vez.
     */
    public synchronized Map<String, String> salvar(String wo, String os, String dataAgendamento,
                                                   String horaAgendamento, String tecnico,
                                                   String subcontratada, String status,
                                                   String observacoes) {
        String chave = limpar(wo);
        Map<String, String> anterior = cache.get(chave);
        String agora = LocalDateTime.now().format(ISO);

        Map<String, String> registro = new LinkedHashMap<>();
        registro.put("wo", chave);
        registro.put("os", limpar(os));
        registro.put("data_agendamento", limpar(dataAgendamento));
        registro.put("hora_agendamento", limpar(horaAgendamento));
        registro.put("tecnico", limpar(tecnico));
        registro.put("subcontratada", limpar(subcontratada));
        registro.put("status", limpar(status));
        registro.put("observacoes", limpar(observacoes));

        String encaminhado = anterior == null ? "" : anterior.getOrDefault("encaminhado_em", "");
        if (encaminhado.isBlank() && !limpar(subcontratada).isBlank()) {
            encaminhado = agora;
        }
        registro.put("encaminhado_em", encaminhado);

        String osRegistrada = anterior == null ? "" : anterior.getOrDefault("os_registrada_em", "");
        if (osRegistrada.isBlank() && !limpar(os).isBlank()) {
            osRegistrada = agora;
        }
        registro.put("os_registrada_em", osRegistrada);
        registro.put("atualizado_em", agora);

        cache.put(chave, registro);
        gravar();
        return registro;
    }

    /** Remove a OS de um chamado. */
    public synchronized void remover(String wo) {
        if (cache.remove(limpar(wo)) != null) {
            gravar();
        }
    }

    /** OS de um chamado, ou null quando ainda nao foi preenchida. */
    public Map<String, String> buscar(String wo) {
        return cache.get(limpar(wo));
    }

    public List<Map<String, String>> todos() {
        return new ArrayList<>(cache.values());
    }

    private static String limpar(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
