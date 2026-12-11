package com.example.dashboard_presencial;

import java.awt.Desktop;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Comportamento de executavel do painel: descobre a pasta ao lado do jar, guarda a
 * porta escolhida pelo Windows em porta.txt e abre o navegador.
 *
 * Fica tudo no proprio jar para o duplo clique nao depender de Windows Script Host
 * nem de script em lote.
 */
public final class PainelExecutavel {

    private static final String ARQUIVO_PORTA = "porta.txt";

    private PainelExecutavel() {
    }

    /** Pasta do jar (ou a pasta de trabalho, quando roda pelo IntelliJ). */
    public static Path pastaBase() {
        try {
            URI origem = PainelExecutavel.class.getProtectionDomain().getCodeSource().getLocation().toURI();
            Path caminho = Paths.get(origem).toAbsolutePath();
            if (Files.isRegularFile(caminho)) {
                return caminho.getParent();
            }
            return caminho;
        } catch (Exception e) {
            return Paths.get(System.getProperty("user.dir", ".")).toAbsolutePath();
        }
    }

    public static Path arquivoPorta() {
        return pastaBase().resolve(ARQUIVO_PORTA);
    }

    /** Porta gravada na ultima execucao, ou null quando nao existe. */
    public static Integer portaSalva() {
        try {
            Path arquivo = arquivoPorta();
            if (!Files.isRegularFile(arquivo)) {
                return null;
            }
            String texto = new String(Files.readAllBytes(arquivo), StandardCharsets.UTF_8).trim();
            if (texto.isEmpty()) {
                return null;
            }
            return Integer.valueOf(texto);
        } catch (Exception e) {
            return null;
        }
    }

    public static void gravarPorta(int porta) {
        try {
            Files.write(arquivoPorta(), String.valueOf(porta).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            // sem permissao de escrita: o painel continua funcionando, so nao lembra a porta
        }
    }

    /** O painel ja esta respondendo nessa porta? */
    public static boolean responde(int porta) {
        return responde(porta, null);
    }

    /**
     * O painel ja esta respondendo nessa porta e, quando {@code versaoEsperada}
     * e informada, se e a mesma versao deste executavel.
     */
    public static boolean responde(int porta, String versaoEsperada) {
        if (porta <= 0) {
            return false;
        }
        HttpURLConnection conexao = null;
        try {
            URL url = new URL("http://127.0.0.1:" + porta + "/api/saude");
            conexao = (HttpURLConnection) url.openConnection();
            conexao.setConnectTimeout(1500);
            conexao.setReadTimeout(1500);
            conexao.setRequestMethod("GET");
            if (conexao.getResponseCode() != 200) {
                return false;
            }
            byte[] corpo = conexao.getInputStream().readAllBytes();
            String texto = new String(corpo, StandardCharsets.UTF_8);
            if (!texto.contains("\"ok\"")) {
                return false;
            }
            if (versaoEsperada == null || versaoEsperada.isBlank()) {
                return true;
            }
            return texto.contains("\"versao\":\"" + versaoEsperada + "\"");
        } catch (Exception e) {
            return false;
        } finally {
            if (conexao != null) {
                conexao.disconnect();
            }
        }
    }

    /** Versao declarada em application.properties, lida sem subir o Spring. */
    public static String versao() {
        try (InputStream entrada = PainelExecutavel.class.getResourceAsStream("/application.properties")) {
            if (entrada == null) {
                return "";
            }
            Properties propriedades = new Properties();
            propriedades.load(entrada);
            return propriedades.getProperty("painel.versao", "").trim();
        } catch (Exception e) {
            return "";
        }
    }

    /** A porta ja esta ocupada por outro processo? */
    public static boolean portaOcupada(int porta) {
        if (porta <= 0) {
            return false;
        }
        try (ServerSocket teste = new ServerSocket()) {
            teste.setReuseAddress(false);
            teste.bind(new InetSocketAddress("0.0.0.0", porta));
            return false;
        } catch (Exception e) {
            return true;
        }
    }

    public static void abrirNavegador(String url) {
        // Tela cheia de verdade: Edge/Chrome em modo aplicativo com --start-fullscreen.
        if (abrirEmTelaCheia(url)) {
            return;
        }
        // rundll32 abre o navegador padrao na hora; o Desktop (AWT) pode levar varios segundos para carregar.
        try {
            new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            return;
        } catch (Exception e) {
            // cai no plano B abaixo
        }
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (Exception e) {
            // sem navegador disponivel: o usuario abre o endereco na mao
        }
    }

    /**
     * Abre o painel em janela de aplicativo ja em tela cheia (sem barra de endereco).
     * Retorna false quando nem Edge nem Chrome estao instalados.
     */
    private static boolean abrirEmTelaCheia(String url) {
        for (String caminho : NAVEGADORES) {
            if (!Files.isRegularFile(Paths.get(caminho))) {
                continue;
            }
            try {
                new ProcessBuilder(caminho,
                        "--start-fullscreen",
                        "--app=" + url,
                        "--new-window")
                        .start();
                return true;
            } catch (Exception e) {
                // tenta o proximo navegador
            }
        }
        return false;
    }

    /** Navegadores usados para abrir o painel em tela cheia, na ordem de preferencia. */
    private static final String[] NAVEGADORES = {
            "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe",
            "C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe",
            "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
            "C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe",
    };

    /** Abre o navegador sem travar a inicializacao do Spring. */
    public static void abrirNavegadorAssincrono(String url) {
        Thread thread = new Thread(() -> abrirNavegador(url), "abrir-navegador");
        thread.setDaemon(true);
        thread.start();
    }

    public static boolean navegadorAutomatico() {
        // Na nuvem nao ha navegador para abrir.
        if (System.getenv("PORT") != null) {
            return false;
        }
        return !"false".equalsIgnoreCase(System.getProperty("painel.abrir_navegador", "true"));
    }

    static File pastaData() {
        return pastaBase().resolve("data").toFile();
    }
}
