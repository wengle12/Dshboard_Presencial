package com.example.dashboard_presencial.model;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolve cidade/UF a partir do texto livre da planilha e fornece as
 * coordenadas usadas no mapa.
 */
public final class Geografia {

    /** nome normalizado -> {nome exibido, UF, latitude, longitude} */
    private static final Map<String, Object[]> CIDADES = new LinkedHashMap<>();

    private static final Map<String, Object[]> CAPITAIS = new LinkedHashMap<>();

    /** trecho normalizado encontrado na descrição -> chave de CIDADES */
    private static final Map<String, String> UNIDADES = new LinkedHashMap<>();

    private static final Map<String, String> UF_POR_ESTADO = Map.of("CS", "DF", "BSB", "DF");

    private static final Pattern ACENTOS = Pattern.compile("\\p{M}+");
    private static final Pattern NAO_ALFA = Pattern.compile("[^a-zA-Z0-9/ ]+");
    private static final Pattern ESPACOS = Pattern.compile("\\s+");

    static {
        cidade("salvador", "Salvador", "BA", -12.9714, -38.5014);
        cidade("santo antonio de jesus", "Santo Antônio de Jesus", "BA", -12.9689, -39.2614);
        cidade("lauro de freitas", "Lauro de Freitas", "BA", -12.8944, -38.3272);
        cidade("nova vicosa", "Nova Viçosa", "BA", -17.8919, -39.3739);
        cidade("botupora", "Botuporã", "BA", -13.3778, -42.5169);
        cidade("cipo", "Cipó", "BA", -11.1000, -38.5167);
        cidade("boa nova", "Boa Nova", "BA", -14.3667, -40.2000);
        cidade("antonio goncalves", "Antônio Gonçalves", "BA", -10.5667, -40.2833);

        cidade("recife", "Recife", "PE", -8.0476, -34.8770);
        cidade("arcoverde", "Arcoverde", "PE", -8.4189, -37.0536);
        cidade("abreu e lima", "Abreu e Lima", "PE", -7.9114, -34.9028);
        cidade("ribeirao", "Ribeirão", "PE", -8.5167, -35.3833);
        cidade("toritama", "Toritama", "PE", -8.0000, -36.0500);
        cidade("ingazeira", "Ingazeira", "PE", -7.6667, -37.4500);

        cidade("currais novos", "Currais Novos", "RN", -6.2608, -36.5147);
        cidade("natal", "Natal", "RN", -5.7945, -35.2110);
        cidade("parnamirim", "Parnamirim", "RN", -5.9167, -35.2500);

        cidade("fortaleza", "Fortaleza", "CE", -3.7319, -38.5267);

        cidade("belem", "Belém", "PA", -1.4558, -48.4902);
        cidade("braganca", "Bragança", "PA", -1.0536, -46.7656);
        cidade("rondon do para", "Rondon do Pará", "PA", -4.7778, -48.0667);

        cidade("sao luis", "São Luís", "MA", -2.5307, -44.3068);
        cidade("anajatuba", "Anajatuba", "MA", -3.2667, -44.6167);
        cidade("caxias", "Caxias", "MA", -4.8589, -43.3561);
        cidade("imperatriz", "Imperatriz", "MA", -5.5264, -47.4917);
        cidade("paco do lumiar", "Paço do Lumiar", "MA", -2.5333, -44.1000);

        cidade("coxim", "Coxim", "MS", -18.5067, -54.7600);
        cidade("paranaiba", "Paranaíba", "MS", -19.6772, -51.1908);

        cidade("brasilia", "Brasília", "DF", -15.7939, -47.8828);

        cidade("santo angelo", "Santo Ângelo", "RS", -28.2992, -54.2631);
        cidade("porto alegre", "Porto Alegre", "RS", -30.0346, -51.2177);
        cidade("sapucaia do sul", "Sapucaia do Sul", "RS", -29.8278, -51.1450);
        cidade("sao pedro do sul", "São Pedro do Sul", "RS", -29.6208, -54.1789);
        cidade("putinga", "Putinga", "RS", -28.9833, -52.1500);
        cidade("nova alvorada", "Nova Alvorada", "RS", -28.6833, -52.1667);

        cidade("jatai", "Jataí", "GO", -17.8814, -51.7144);
        cidade("vianopolis", "Vianópolis", "GO", -16.7333, -48.5167);
        cidade("hidrolandia", "Hidrolândia", "GO", -16.9667, -49.2333);

        cidade("serra", "Serra", "ES", -20.1286, -40.3078);
        cidade("mimoso do sul", "Mimoso do Sul", "ES", -21.0639, -41.3661);
        cidade("piuma", "Piúma", "ES", -20.8333, -40.7333);
        cidade("vitoria", "Vitória", "ES", -20.3155, -40.3128);
        cidade("domingos martins", "Domingos Martins", "ES", -20.3667, -40.6667);
        cidade("cariacica", "Cariacica", "ES", -20.3833, -40.5000);

        cidade("barra do ouro", "Barra do Ouro", "TO", -7.6833, -47.6833);
        cidade("pium", "Pium", "TO", -10.1667, -49.1833);
        cidade("goiatins", "Goiatins", "TO", -7.7167, -47.3167);

        cidade("teresina", "Teresina", "PI", -5.0892, -42.8019);
        cidade("piracuruca", "Piracuruca", "PI", -3.9289, -41.7089);
        cidade("matias olimpio", "Matias Olímpio", "PI", -3.7167, -42.5500);
        cidade("sao joao do piaui", "São João do Piauí", "PI", -8.3581, -42.2478);

        cidade("sulina", "Sulina", "PR", -25.7167, -52.7167);
        cidade("toledo", "Toledo", "PR", -24.7136, -53.7431);

        cidade("palhoca", "Palhoça", "SC", -27.6453, -48.6678);

        cidade("joao pessoa", "João Pessoa", "PB", -7.1195, -34.8450);
        cidade("itabaiana", "Itabaiana", "PB", -7.3286, -35.3328);
        cidade("cajazeiras", "Cajazeiras", "PB", -6.8900, -38.5561);
        cidade("catingueira", "Catingueira", "PB", -7.1167, -37.6167);
        cidade("brejo do cruz", "Brejo do Cruz", "PB", -6.3500, -37.5000);
        cidade("pocinhos", "Pocinhos", "PB", -7.0833, -36.0500);

        cidade("cuiaba", "Cuiabá", "MT", -15.6014, -56.0979);
        cidade("sao jose do rio claro", "São José do Rio Claro", "MT", -13.4333, -56.7167);

        cidade("cujubim", "Cujubim", "RO", -9.3667, -62.5833);

        cidade("manaus", "Manaus", "AM", -3.1190, -60.0217);

        cidade("aracaju", "Aracaju", "SE", -10.9472, -37.0731);

        capital("AC", "Rio Branco", -9.9754, -67.8243);
        capital("AL", "Maceió", -9.6658, -35.7353);
        capital("AM", "Manaus", -3.1190, -60.0217);
        capital("AP", "Macapá", 0.0349, -51.0694);
        capital("BA", "Salvador", -12.9714, -38.5014);
        capital("CE", "Fortaleza", -3.7319, -38.5267);
        capital("DF", "Brasília", -15.7939, -47.8828);
        capital("ES", "Vitória", -20.3155, -40.3128);
        capital("GO", "Goiânia", -16.6869, -49.2648);
        capital("MA", "São Luís", -2.5307, -44.3068);
        capital("MG", "Belo Horizonte", -19.9167, -43.9345);
        capital("MS", "Campo Grande", -20.4697, -54.6201);
        capital("MT", "Cuiabá", -15.6014, -56.0979);
        capital("PA", "Belém", -1.4558, -48.4902);
        capital("PB", "João Pessoa", -7.1195, -34.8450);
        capital("PE", "Recife", -8.0476, -34.8770);
        capital("PI", "Teresina", -5.0892, -42.8019);
        capital("PR", "Curitiba", -25.4284, -49.2733);
        capital("RJ", "Rio de Janeiro", -22.9068, -43.1729);
        capital("RN", "Natal", -5.7945, -35.2110);
        capital("RO", "Porto Velho", -8.7608, -63.8999);
        capital("RR", "Boa Vista", 2.8235, -60.6758);
        capital("RS", "Porto Alegre", -30.0346, -51.2177);
        capital("SC", "Florianópolis", -27.5954, -48.5480);
        capital("SE", "Aracaju", -10.9472, -37.0731);
        capital("SP", "São Paulo", -23.5505, -46.6333);
        capital("TO", "Palmas", -10.1681, -48.3317);

        unidade("rodolfo teofilo", "fortaleza");
        unidade("gerae/pa", "belem");
        unidade("gerae-01", "fortaleza");
        unidade("gerae 1", "salvador");
        unidade("cee comercio", "salvador");
        unidade("complexo piraja", "salvador");
        unidade("vila jardim", "porto alegre");
        unidade("norton chaves", "natal");
        unidade("lagoa nova", "natal");
        unidade("geope", "vitoria");
        unidade("geven", "vitoria");
        unidade("carapina", "serra");
        unidade("jacaraibe", "serra");
        unidade("expedito garcia", "cariacica");
        unidade("coa jpa", "joao pessoa");
        unidade("cli up recife", "recife");
        unidade("sgcin/pe", "recife");
        unidade("estrada da bataha", "recife");
        unidade("estrada da batalha", "recife");
        unidade("icoaraci", "belem");
        unidade("saldanha", "manaus");
        unidade("reate 01", "teresina");
        unidade("reate 05", "santo angelo");
        unidade("catuipe", "santo angelo");
        unidade("nova alvourada", "nova alvorada");
        unidade("palacio do planalto", "brasilia");
        unidade("tres poderes", "brasilia");
        unidade("sibs", "brasilia");
        unidade("eqn 204", "brasilia");
        unidade("qd 1 mr 6", "brasilia");
        unidade("cnn 01", "brasilia");
        unidade("asa norte", "brasilia");
        unidade("inovalab", "brasilia");
        unidade("delab", "brasilia");
        unidade("sejur", "brasilia");
        unidade("epaminondas nogueira", "teresina");
        unidade("magalhaes de almeida", "sao luis");
        unidade("padre luis risso", "sao luis");
        unidade("dayse de sousa", "sao luis");
        unidade("holandeses", "sao luis");
        unidade("calhau", "sao luis");
        unidade("rodoviaria", "sao luis");
        unidade("olegario ferreira", "salvador");
        unidade("conego pereira", "salvador");
        unidade("nelson de castro", "botupora");
        unidade("sgsec", "cuiaba");
    }

    private Geografia() {
    }

    private static void cidade(String chave, String nome, String uf, double lat, double lon) {
        CIDADES.put(chave, new Object[]{nome, uf, lat, lon});
    }

    private static void capital(String uf, String nome, double lat, double lon) {
        CAPITAIS.put(uf, new Object[]{nome, uf, lat, lon});
    }

    private static void unidade(String trecho, String chaveCidade) {
        UNIDADES.put(trecho, chaveCidade);
    }

    /** Minúsculas, sem acento, espaços colapsados. */
    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String t = Normalizer.normalize(texto.replace('\u00a0', ' '), Normalizer.Form.NFD);
        t = ACENTOS.matcher(t).replaceAll("");
        t = NAO_ALFA.matcher(t).replaceAll(" ");
        t = ESPACOS.matcher(t).replaceAll(" ").trim();
        return t.toLowerCase();
    }

    /** "SE/BA" -> "BA"; "CS" -> "DF"; "SE/BSB" -> "DF". */
    public static String ufDoEstado(String estado) {
        if (estado == null || estado.isBlank()) {
            return "";
        }
        String e = estado.trim().toUpperCase();
        int barra = e.lastIndexOf('/');
        if (barra >= 0) {
            e = e.substring(barra + 1).trim();
        }
        return UF_POR_ESTADO.getOrDefault(e, e);
    }

    /** Resultado da resolução geográfica de um chamado. */
    public record Localidade(String cidade, String uf, Double lat, Double lon, boolean aproximado) {
    }

    /**
     * Ordem de tentativa: unidades conhecidas -> nome de município no texto ->
     * capital da UF (marcada como aproximada).
     */
    public static Localidade resolver(String estado, String... textos) {
        String uf = ufDoEstado(estado);
        StringBuilder sb = new StringBuilder();
        for (String t : textos) {
            if (t != null && !t.isBlank()) {
                if (sb.length() > 0) {
                    sb.append(" | ");
                }
                sb.append(t);
            }
        }
        String corpus = normalizar(sb.toString());

        for (Map.Entry<String, String> e : UNIDADES.entrySet()) {
            if (corpus.contains(e.getKey())) {
                Object[] c = CIDADES.get(e.getValue());
                return new Localidade((String) c[0], (String) c[1], (Double) c[2], (Double) c[3], false);
            }
        }

        for (Map.Entry<String, Object[]> e : CIDADES.entrySet()) {
            if (Pattern.compile("\\b" + Pattern.quote(e.getKey()) + "\\b").matcher(corpus).find()) {
                Object[] c = e.getValue();
                return new Localidade((String) c[0], (String) c[1], (Double) c[2], (Double) c[3], false);
            }
        }

        Object[] capital = CAPITAIS.get(uf);
        if (capital != null) {
            return new Localidade((String) capital[0], (String) capital[1],
                    (Double) capital[2], (Double) capital[3], true);
        }

        return new Localidade("Não identificada", uf.isBlank() ? "—" : uf, null, null, true);
    }

    /** Chaves de UNIDADES ordenadas da mais longa para a mais curta. */
    static List<String> unidadesPorTamanho() {
        List<String> chaves = new ArrayList<>(UNIDADES.keySet());
        chaves.sort(Comparator.comparingInt(String::length).reversed());
        return chaves;
    }

    static Matcher matcher(Pattern p, String texto) {
        return p.matcher(texto);
    }
}
