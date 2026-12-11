package com.example.dashboard_presencial.controller;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.example.dashboard_presencial.model.RepositorioChamados;

/**
 * Controller da view principal: entrega o painel para projeção em TV.
 */
@Controller
public class DashboardController {

    private final RepositorioChamados repositorio;
    private final String titulo;
    private final int intervalo;

    public DashboardController(RepositorioChamados repositorio,
                               @Value("${painel.titulo:Painel de Chamados Pendentes}") String titulo,
                               @Value("${painel.intervalo:30}") int intervalo) {
        this.repositorio = repositorio;
        this.titulo = titulo;
        this.intervalo = intervalo;
    }

    @GetMapping("/")
    public String index(Model model) {
        Map<String, Object> meta = repositorio.meta();
        model.addAttribute("titulo", titulo);
        model.addAttribute("intervalo", intervalo);
        model.addAttribute("meta", meta);
        return "index";
    }

    /** Tela de acesso; o POST fica a cargo do filtro de seguranca. */
    @GetMapping("/login")
    public String login() {
        return "login";
    }
}
