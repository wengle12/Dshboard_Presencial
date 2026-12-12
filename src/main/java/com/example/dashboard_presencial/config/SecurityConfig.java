package com.example.dashboard_presencial.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Acesso restrito ao painel por usuário e senha fixos.
 *
 * <p>Um único usuário em memória, sem expiração de senha e sem bloqueio por
 * tentativas: credencial errada apenas devolve "usuário ou senha inválidos".
 * A sessão é encerrada por {@code /sair} ou pelo timeout do servidor.</p>
 */
@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder codificadorSenha() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public InMemoryUserDetailsManager usuarios(
            @Value("${painel.usuario:Montreal}") String usuario,
            @Value("${painel.senha:Montreal@2027}") String senha,
            PasswordEncoder codificador) {

        UserDetails detalhes = User.withUsername(usuario)
                .password(codificador.encode(senha))
                .roles("PAINEL")
                .build();
        return new InMemoryUserDetailsManager(detalhes);
    }

    @Bean
    public SecurityFilterChain filtros(HttpSecurity http) throws Exception {
        http
                .csrf(protecao -> protecao.ignoringRequestMatchers("/api/**"))
                .authorizeHttpRequests(autorizacao -> autorizacao
                        // tela de login e recursos que ela precisa
                        .requestMatchers("/login", "/css/**", "/js/**", "/images/**",
                                "/vendor/**", "/favicon.ico", "/error").permitAll()
                        // usado pelo proprio executavel para saber se o painel ja subiu
                        .requestMatchers("/api/saude").permitAll()
                        .anyRequest().authenticated())
                .formLogin(formulario -> formulario
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("usuario")
                        .passwordParameter("senha")
                        .defaultSuccessUrl("/", true)
                        .failureUrl("/login?erro")
                        .permitAll())
                .logout(saida -> saida
                        .logoutUrl("/sair")
                        .logoutSuccessUrl("/login?saiu")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID")
                        .permitAll())
                // Sem sessao, a API responde 401 em JSON em vez de redirecionar
                // para /login: o fetch do painel recebia HTML e mostrava "Erro".
                .exceptionHandling(excecao -> excecao.authenticationEntryPoint((req, res, e) -> {
                    if (req.getRequestURI().startsWith("/api/")) {
                        res.setStatus(401);
                        res.setContentType("application/json;charset=UTF-8");
                        res.getWriter().write("{\"ok\":false,\"erro\":\"sessao_expirada\"}");
                    } else {
                        res.sendRedirect("/login");
                    }
                }));
        return http.build();
    }
}
