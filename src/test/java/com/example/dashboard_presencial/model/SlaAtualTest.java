package com.example.dashboard_presencial.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SlaAtualTest {

    @Test
    void padraoTemPrazoDeQuatroHoras() {
        assertEquals("Dentro do prazo", Chamado.situacaoSla(3.0, "PADRÃO"));
        assertEquals("Dentro do prazo", Chamado.situacaoSla(4.0, "PADRÃO"));
        assertEquals("Em risco", Chamado.situacaoSla(4.1, "PADRÃO"));
        assertEquals("Em risco", Chamado.situacaoSla(5.0, "PADRÃO"));
    }

    @Test
    void presencialTemPrazoDeOitoHoras() {
        assertEquals("Dentro do prazo", Chamado.situacaoSla(5.0, "PRESENCIAL AUTORIZADO"));
        assertEquals("Dentro do prazo", Chamado.situacaoSla(8.0, "PRESENCIAL AGENDADO"));
        assertEquals("Em risco", Chamado.situacaoSla(8.1, "PRESENCIAL AUTORIZADO"));
        assertEquals("Em risco", Chamado.situacaoSla(9.0, "PRESENCIAL AGENDADO"));
    }

    @Test
    void semDistribuicaoContinuaSemSituacao() {
        assertEquals("Sem distribuição", Chamado.situacaoSla(null, "PADRÃO"));
    }

    @Test
    void prazoPorModalidade() {
        assertEquals(4.0, Chamado.prazoHoras("PADRÃO"));
        assertEquals(8.0, Chamado.prazoHoras("PRESENCIAL AUTORIZADO"));
        assertEquals(8.0, Chamado.prazoHoras("PRESENCIAL AGENDADO"));
    }
}
