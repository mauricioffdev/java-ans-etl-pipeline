package com.mauricioffdev.intuitive.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import java.util.List;
import java.util.Map;

/**
 * Controller responsável por gerenciar a camada de visualização dos dados.
 * Utiliza Spring MVC para trafegar os dados do banco para o template Thymeleaf.
 */
@Controller
public class DemonstracaoController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * Rota principal (Home) que exibe a tabela de demonstrações.
     */
    @GetMapping("/")
    public String exibirDashboard(Model model) {
        // QUERY ANALÍTICA: Seleciona dados enriquecidos ordenados por maior valor
        // Nota: O limite de 100 é um trade-off para garantir fluidez na renderização da página
        String sql = "SELECT * FROM demonstracoes_financeiras ORDER BY valor_saldo DESC LIMIT 100";

        try {
            List<Map<String, Object>> listaDados = jdbcTemplate.queryForList(sql);

            // Passa a lista para o objeto Model, que será acessado pelo HTML (index.html)
            model.addAttribute("dados", listaDados);

        } catch (Exception e) {
            model.addAttribute("erro", "Erro ao carregar dados do banco: " + e.getMessage());
        }

        return "index"; // Retorna o arquivo index.html em src/main/resources/templates
    }
}