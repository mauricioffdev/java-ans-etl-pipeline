package com.mauricioffdev.intuitive.etl; // Verifique se o pacote está correto

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class TesteCrawlerRunner implements CommandLineRunner {

    @Autowired
    private AnsCrawlerService crawlerService;

    @Autowired
    private AnsFileProcessor fileProcessor;

    @Autowired
    private DatabaseLoaderService databaseLoader; // <--- Injeção do novo serviço

    @Override
    public void run(String... args) throws Exception {
        System.out.println("=== 1. BUSCANDO LINKS DA ANS ===");

        try {
            List<String> links = crawlerService.buscarArquivosUltimosTrimestres();

            if (!links.isEmpty()) {
                System.out.println("=== 2. INICIANDO ETL (DOWNLOAD -> FILTRO -> CSV UNIFICADO) ===");
                fileProcessor.processarMultiplosZips(links);

                // --- NOVO BLOCO ---
                System.out.println("=== 3. CARREGANDO NO BANCO DE DADOS (MYSQL) ===");
                databaseLoader.carregarCsvNoBanco();
                // ------------------

                System.out.println("=== PROCESSO FINALIZADO COM SUCESSO ===");

            } else {
                System.out.println("Nenhum link encontrado.");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}