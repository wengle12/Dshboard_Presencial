package com.example.dashboard_presencial.controller;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.dashboard_presencial.model.Chamado;
import com.example.dashboard_presencial.model.RepositorioChamados;
import com.example.dashboard_presencial.model.RepositorioOs;

/**
 * API consumida pelo painel: dados completos, OS digitada no painel,
 * verificacao de saude e exportacao.
 */
@RestController
public class ApiController {

    private static final String[][] CAMPOS_CSV = {
            {"wo", "WO"}, {"requisicao", "Requisicao"}, {"estado", "Estado"}, {"uf", "UF"},
            {"cidade", "Cidade"}, {"cliente", "Cliente"}, {"status", "Status"},
            {"modalidade", "Modalidade"}, {"grupo", "Grupo"}, {"designado", "Designado"},
            {"cat1", "Categoria"}, {"cat2", "Subcategoria"}, {"cat3", "Detalhe"},
            {"sumario", "Sumario"}, {"prioridade", "Prioridade"},
            {"horas_distribuicao", "Horas desde a distribuicao"}, {"situacao_sla", "Situacao SLA"},
            {"os", "OS"}, {"data_agendamento", "Data do agendamento"},
            {"hora_agendamento", "Hora do agendamento"}, {"tecnico", "Tecnico"},
            {"data_abertura", "Data abertura"}, {"data_atribuicao", "Data atribuicao"},
            {"pib", "PIB"}, {"mcu", "MCU"}, {"local", "Local de atendimento"},
    };

    private final RepositorioChamados repositorio;
    private final RepositorioOs repositorioOs;
    private final String versao;

    public ApiController(RepositorioChamados repositorio, RepositorioOs repositorioOs,
                         @Value("${painel.versao:0}") String versao) {
        this.repositorio = repositorio;
        this.repositorioOs = repositorioOs;
        this.versao = versao;
    }

    @GetMapping("/api/dados")
    public Map<String, Object> dados() {
        List<Map<String, Object>> registros = new ArrayList<>();
        for (Chamado chamado : repositorio.todos()) {
            registros.add(linha(chamado));
        }
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("meta", repositorio.meta());
        corpo.put("registros", registros);
        return corpo;
    }

    /** Grava a OS digitada no painel para um chamado. */
    @PostMapping("/api/os")
    public Map<String, Object> salvarOs(@RequestBody Map<String, String> corpo) {
        String wo = corpo.getOrDefault("wo", "");
        Map<String, String> registro = repositorioOs.salvar(
                wo,
                corpo.getOrDefault("os", ""),
                corpo.getOrDefault("data_agendamento", ""),
                corpo.getOrDefault("hora_agendamento", ""),
                corpo.getOrDefault("tecnico", ""),
                corpo.getOrDefault("subcontratada", ""),
                corpo.getOrDefault("status", ""),
                corpo.getOrDefault("observacoes", ""));
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("ok", !registro.get("wo").isBlank());
        resposta.put("registro", registro);
        return resposta;
    }

    /** Apaga a OS de um chamado. */
    @DeleteMapping("/api/os/{wo}")
    public Map<String, Object> removerOs(@PathVariable String wo) {
        repositorioOs.remover(wo);
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("ok", true);
        return resposta;
    }

    @GetMapping("/api/saude")
    public Map<String, Object> saude() {
        Map<String, Object> meta = repositorio.meta();
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("ok", meta.get("erro") == null);
        corpo.put("total", meta.get("total"));
        corpo.put("lido_em", meta.get("lido_em"));
        corpo.put("erro", meta.get("erro"));
        corpo.put("versao", versao);
        return corpo;
    }

    @GetMapping("/api/endereco")
    public Map<String, Object> endereco(HttpServletRequest requisicao) {
        String ip = ipDaRede();
        int porta = requisicao.getLocalPort();
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("ip", ip);
        corpo.put("porta", porta);
        corpo.put("url", ip == null ? null : "http://" + ip + ":" + porta + "/");
        return corpo;
    }

    /** Primeiro IPv4 de rede local (nao loopback) desta maquina. */
    private static String ipDaRede() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface rede = interfaces.nextElement();
                if (!rede.isUp() || rede.isLoopback() || rede.isVirtual()) {
                    continue;
                }
                Enumeration<InetAddress> enderecos = rede.getInetAddresses();
                while (enderecos.hasMoreElements()) {
                    InetAddress endereco = enderecos.nextElement();
                    if (endereco instanceof Inet4Address && endereco.isSiteLocalAddress()) {
                        return endereco.getHostAddress();
                    }
                }
            }
        } catch (Exception e) {
            // sem rede local: o painel cai no endereco do proprio navegador
        }
        return null;
    }

    @GetMapping("/api/exportar.csv")
    public ResponseEntity<byte[]> exportar(@RequestParam Map<String, String> filtros) {
        List<Map<String, Object>> registros = new ArrayList<>();
        for (Chamado chamado : repositorio.todos()) {
            Map<String, Object> linha = linha(chamado);
            if (combina(linha, filtros)) {
                registros.add(linha);
            }
        }

        StringBuilder csv = new StringBuilder("\ufeff");
        for (int i = 0; i < CAMPOS_CSV.length; i++) {
            csv.append(i == 0 ? "" : ";").append(CAMPOS_CSV[i][1]);
        }
        csv.append("\r\n");

        for (Map<String, Object> linha : registros) {
            for (int i = 0; i < CAMPOS_CSV.length; i++) {
                if (i > 0) {
                    csv.append(';');
                }
                csv.append(celula(linha.get(CAMPOS_CSV[i][0])));
            }
            csv.append("\r\n");
        }

        byte[] conteudo = csv.toString().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=chamados_presenciais.csv")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(conteudo);
    }

    /** Chamado + OS digitada no painel, com os nomes snake_case usados na tela. */
    private Map<String, Object> linha(Chamado c) {
        Map<String, Object> linha = new LinkedHashMap<>();
        linha.put("wo", c.wo());
        linha.put("requisicao", c.requisicao());
        linha.put("estado", c.estado());
        linha.put("uf", c.uf());
        linha.put("cidade", c.cidade());
        linha.put("cliente", c.cliente());
        linha.put("status", c.status());
        linha.put("modalidade", c.modalidade());
        linha.put("grupo", c.grupo());
        linha.put("designado", c.designado());
        linha.put("cat1", c.cat1());
        linha.put("cat2", c.cat2());
        linha.put("cat3", c.cat3());
        linha.put("sumario", c.sumario());
        linha.put("prioridade", c.prioridade());
        linha.put("faixa", c.faixa());
        linha.put("tempo", c.tempo());
        linha.put("horas", c.horas());
        linha.put("horas_distribuicao", c.horasDistribuicao());
        linha.put("situacao_sla", c.situacaoSla());
        linha.put("data_abertura", c.dataAbertura());
        linha.put("data_atribuicao", c.dataAtribuicao());
        linha.put("pib", c.pib());
        linha.put("mcu", c.mcu());
        linha.put("local", c.local());
        linha.put("lat", c.lat());
        linha.put("lon", c.lon());
        linha.put("cidade_aproximada", c.cidadeAproximada());

        Map<String, String> os = repositorioOs.buscar(c.wo());
        linha.put("os", os == null ? "" : os.getOrDefault("os", ""));
        linha.put("data_agendamento", os == null ? "" : os.getOrDefault("data_agendamento", ""));
        linha.put("hora_agendamento", os == null ? "" : os.getOrDefault("hora_agendamento", ""));
        linha.put("tecnico", os == null ? "" : os.getOrDefault("tecnico", ""));
        linha.put("subcontratada", os == null ? "" : os.getOrDefault("subcontratada", ""));
        linha.put("status_presencial", os == null ? "" : os.getOrDefault("status", ""));
        linha.put("observacoes", os == null ? "" : os.getOrDefault("observacoes", ""));
        linha.put("encaminhado_em", os == null ? "" : os.getOrDefault("encaminhado_em", ""));
        linha.put("os_registrada_em", os == null ? "" : os.getOrDefault("os_registrada_em", ""));
        linha.put("atualizado_em", os == null ? "" : os.getOrDefault("atualizado_em", ""));
        return linha;
    }

    private boolean combina(Map<String, Object> linha, Map<String, String> filtros) {
        for (Map.Entry<String, String> filtro : filtros.entrySet()) {
            if (!linha.containsKey(filtro.getKey()) || filtro.getValue() == null || filtro.getValue().isBlank()) {
                continue;
            }
            Object valor = linha.get(filtro.getKey());
            if (valor == null || !valor.toString().equals(filtro.getValue())) {
                return false;
            }
        }
        return true;
    }

    private String celula(Object valor) {
        if (valor == null) {
            return "";
        }
        String texto = valor.toString().replace("\"", "\"\"");
        return texto.contains(";") || texto.contains("\n") || texto.contains("\"")
                ? '"' + texto + '"'
                : texto;
    }
}
