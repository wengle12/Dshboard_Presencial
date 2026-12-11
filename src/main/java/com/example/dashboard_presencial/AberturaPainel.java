package com.example.dashboard_presencial;

import com.example.dashboard_presencial.model.RepositorioChamados;
import org.springframework.boot.web.server.context.WebServerInitializedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;

/**
 * Quando o servidor sobe, grava a porta escolhida pelo Windows em porta.txt, le a planilha
 * e so entao abre o navegador. Assim a pagina ja abre com os dados prontos, sem ficar
 * carregando.
 */
@Component
public class AberturaPainel implements ApplicationListener<WebServerInitializedEvent> {

    private final RepositorioChamados repositorio;

    public AberturaPainel(RepositorioChamados repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public void onApplicationEvent(WebServerInitializedEvent evento) {
        int porta = evento.getWebServer().getPort();
        PainelExecutavel.gravarPorta(porta);
        Thread thread = new Thread(() -> {
            try {
                repositorio.todos();
            } catch (Exception e) {
                // a pagina mostra o erro de leitura sozinha
            }
            if (PainelExecutavel.navegadorAutomatico()) {
                PainelExecutavel.abrirNavegador("http://localhost:" + porta);
            }
        }, "preparar-painel");
        thread.setDaemon(true);
        thread.start();
    }
}
