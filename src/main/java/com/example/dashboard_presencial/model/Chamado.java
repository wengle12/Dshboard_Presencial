package com.example.dashboard_presencial.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Um chamado (WO) pendente, já normalizado a partir de uma linha da planilha.
 */
public record Chamado(
        String wo,
        String requisicao,
        String cat1,
        String cat2,
        String cat3,
        String matricula,
        String cliente,
        String estado,
        String uf,
        String mcu,
        String descricao,
        String sumario,
        String prioridade,
        String status,
        String dataAtribuicao,
        String grupo,
        String designado,
        String pib,
        String dataAbertura,
        String faixa,
        String tempo,
        Double horas,
        Double horasDistribuicao,
        String modalidade,
        String situacaoSla,
        String cidade,
        Double lat,
        Double lon,
        boolean cidadeAproximada,
        String local
) {

    /** Índices (0-based) das colunas usadas na aba "QUANTIDADE DE WO PENDENTES DE A". */
    public static final int COL_WO = 1;
    public static final int COL_REQUISICAO = 2;
    public static final int COL_CAT1 = 4;
    public static final int COL_CAT2 = 5;
    public static final int COL_CAT3 = 6;
    public static final int COL_MATRICULA = 8;
    public static final int COL_CLIENTE = 9;
    public static final int COL_ESTADO = 10;
    public static final int COL_MCU = 11;
    public static final int COL_DESCRICAO = 12;
    public static final int COL_SUMARIO = 14;
    public static final int COL_PRIORIDADE = 15;
    public static final int COL_STATUS = 16;
    public static final int COL_DATA_ATRIBUICAO = 17;
    public static final int COL_GRUPO = 18;
    public static final int COL_DESIGNADO = 19;
    public static final int COL_PIB = 20;
    public static final int COL_DATA_ABERTURA = 21;
    public static final int COL_FAIXA = 22;
    public static final int COL_TEMPO = 23;

    /** Primeira linha de dados (1-based). */
    public static final int LINHA_INICIAL = 9;

    /** Prazo do atendimento padrão, em horas, contado da distribuição. */
    public static final double PRAZO_PADRAO_HORAS = 4.0;

    /** Prazo do atendimento presencial, em horas, contado da distribuição. */
    public static final double PRAZO_PRESENCIAL_HORAS = 8.0;

    private static final Pattern CORTE_LOCAL = Pattern.compile(
            "(Informe a localidade|Informe sua localiza|PIB\\s*:|Matr[íi]cula|Telefone|Localiza[çc][ãa]o f[íi]sica|"
                    + "Nome do equipamento|Nome da unidade|Endere[çc]o IP|MCU da unidade|Descri[çc][ãa]o|Tipo de|"
                    + "Status do|CEP|Cep|cep|Nome do solicitante|Nome da ag[êe]ncia|STO|In[íi]cio da ocorr|Descrever)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern LOCAL = Pattern.compile(
            "Local de atendimento\\s*:\\s*(.+)", Pattern.CASE_INSENSITIVE);

    private static final Pattern UNIDADE = Pattern.compile(
            "Nome da unidade\\s*:\\s*(.+)", Pattern.CASE_INSENSITIVE);

    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    public static Chamado fromRow(Object[] linha) {
        String estado = texto(linha, COL_ESTADO);
        String descricao = texto(linha, COL_DESCRICAO);
        String local = localAtendimento(descricao);
        String faixa = texto(linha, COL_FAIXA);
        Double horas = horas(texto(linha, COL_TEMPO));
        String grupo = texto(linha, COL_GRUPO);
        String dataAtribuicao = texto(linha, COL_DATA_ATRIBUICAO);
        Double horasDistribuicao = horasDesde(dataAtribuicao);

        Geografia.Localidade geo = Geografia.resolver(estado, local, descricao);

        return new Chamado(
                texto(linha, COL_WO),
                texto(linha, COL_REQUISICAO),
                ouPadrao(texto(linha, COL_CAT1), "Não informado"),
                ouPadrao(texto(linha, COL_CAT2), "Não informado"),
                ouPadrao(texto(linha, COL_CAT3), "Não informado"),
                texto(linha, COL_MATRICULA),
                ouPadrao(texto(linha, COL_CLIENTE), "Não informado"),
                ouPadrao(estado, "Não informado"),
                geo.uf(),
                texto(linha, COL_MCU),
                descricao,
                ouPadrao(texto(linha, COL_SUMARIO), "Não informado"),
                ouPadrao(texto(linha, COL_PRIORIDADE), "Não informada"),
                ouPadrao(texto(linha, COL_STATUS), "Não informado"),
                texto(linha, COL_DATA_ATRIBUICAO),
                ouPadrao(grupo, "Não informado"),
                ouPadrao(texto(linha, COL_DESIGNADO), "Não designado"),
                texto(linha, COL_PIB),
                texto(linha, COL_DATA_ABERTURA),
                ouPadrao(faixa, "Não informada"),
                texto(linha, COL_TEMPO),
                horas,
                horasDistribuicao,
                modalidadeDoGrupo(grupo),
                situacaoSla(horasDistribuicao, modalidadeDoGrupo(grupo)),
                geo.cidade(),
                geo.lat(),
                geo.lon(),
                geo.aproximado(),
                local
        );
    }

    // -- normalização -------------------------------------------------------

    private static String texto(Object[] linha, int indice) {
        if (linha == null || indice >= linha.length) {
            return "";
        }
        Object valor = linha[indice];
        if (valor == null) {
            return "";
        }
        if (valor instanceof LocalDateTime data) {
            return data.format(ISO);
        }
        return valor.toString().replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
    }

    private static String ouPadrao(String valor, String padrao) {
        return valor == null || valor.isBlank() ? padrao : valor;
    }

    /** "53:30:48" -> 53.51 (horas decimais). */
    static Double horas(String tempo) {
        if (tempo == null || tempo.isBlank()) {
            return null;
        }
        String[] partes = tempo.split(":");
        if (partes.length != 3) {
            return null;
        }
        try {
            int h = Integer.parseInt(partes[0].trim());
            int m = Integer.parseInt(partes[1].trim());
            int s = Integer.parseInt(partes[2].trim());
            return Math.round((h + m / 60.0 + s / 3600.0) * 100) / 100.0;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Classifica o chamado pela modalidade de atendimento do grupo. */
    static String modalidadeDoGrupo(String grupo) {
        String g = Geografia.normalizar(grupo);
        if (g.contains("presencial autorizado")) {
            return "PRESENCIAL AUTORIZADO";
        }
        if (g.contains("presencial agendado")) {
            return "PRESENCIAL AGENDADO";
        }
        return "PADRÃO";
    }

    /**
     * Regra deste painel: o relógio começa na distribuição (DATA ATRIBUICAO).
     * O prazo depende da modalidade: 4 horas para o atendimento padrão e
     * 8 horas para o presencial (autorizado ou agendado).
     */
    static String situacaoSla(Double horasDistribuicao, String modalidade) {
        if (horasDistribuicao == null) {
            return "Sem distribuição";
        }
        return horasDistribuicao <= prazoHoras(modalidade) ? "Dentro do prazo" : "Em risco";
    }

    /** Prazo em horas conforme a modalidade do chamado. */
    public static double prazoHoras(String modalidade) {
        if (modalidade != null && modalidade.startsWith("PRESENCIAL")) {
            return PRAZO_PRESENCIAL_HORAS;
        }
        return PRAZO_PADRAO_HORAS;
    }

    /** Horas corridas desde a distribuição até agora. */
    static Double horasDesde(String dataIso) {
        if (dataIso == null || dataIso.isBlank()) {
            return null;
        }
        try {
            LocalDateTime inicio = LocalDateTime.parse(dataIso, ISO);
            double horas = java.time.Duration.between(inicio, LocalDateTime.now()).toMinutes() / 60.0;
            return Math.round(Math.max(horas, 0) * 100) / 100.0;
        } catch (Exception e) {
            return null;
        }
    }

    /** Extrai o trecho de "Local de atendimento" / "Nome da unidade" já limpo. */
    static String localAtendimento(String descricao) {
        if (descricao == null || descricao.isBlank()) {
            return "";
        }
        for (Pattern p : new Pattern[]{LOCAL, UNIDADE}) {
            Matcher m = p.matcher(descricao);
            if (m.find()) {
                String valor = CORTE_LOCAL.split(m.group(1))[0];
                return valor.replaceAll("^[\\s\\-.,;]+|[\\s\\-.,;]+$", "");
            }
        }
        return "";
    }
}
