package com.mauricioffdev.intuitive.etl;

import com.opencsv.CSVParser;
import com.opencsv.CSVParserBuilder;
import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Date;
import java.util.ArrayList;
import java.util.List;

/**
 * Serviço responsável pela carga de dados (Loading) do CSV para o Banco de Dados.
 * Utiliza estratégia de Batch Update para alta performance.
 */
@Slf4j
@Service
public class DatabaseLoaderService {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final String ARQUIVO_CSV = "dados_consolidados.csv";
    private static final int TAMANHO_LOTE = 500; // Define quantos inserts são enviados por vez ao banco

    public void carregarCsvNoBanco() {
        log.info("Iniciando importação do CSV para o MySQL...");

        if (!Files.exists(Path.of(ARQUIVO_CSV))) {
            log.error("Arquivo {} não encontrado! Execute a etapa de Crawler primeiro.", ARQUIVO_CSV);
            return;
        }

        // 1. Limpeza da tabela para garantir idempotência (rodar várias vezes sem duplicar)
        try {
            jdbcTemplate.execute("TRUNCATE TABLE demonstracoes_financeiras");
            log.info("Tabela 'demonstracoes_financeiras' limpa com sucesso.");
        } catch (Exception e) {
            log.warn("Não foi possível limpar a tabela (pode ser a primeira execução): {}", e.getMessage());
        }

        // SQL Parametrizado (Proteção contra SQL Injection e otimizado pelo Driver)
        String sql = "INSERT INTO demonstracoes_financeiras " +
                "(data_referencia, reg_ans, cd_conta_contabil, descricao, valor_saldo, razao_social, cnpj) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)";

        List<Object[]> loteArgs = new ArrayList<>();

        try (Reader reader = Files.newBufferedReader(Path.of(ARQUIVO_CSV), StandardCharsets.UTF_8)) {

            // Configura o parser para ler vírgula (padrão do CSVWriter que usamos na etapa anterior)
            CSVParser parser = new CSVParserBuilder()
                    .withSeparator(',')
                    .withIgnoreQuotations(false) // Respeita as aspas geradas pelo CSVWriter
                    .build();

            CSVReader csvReader = new CSVReaderBuilder(reader)
                    .withCSVParser(parser)
                    .withSkipLines(1) // Importante: Pular o cabeçalho
                    .build();

            String[] linha;
            int totalProcessado = 0;

            // Itera sobre as linhas do CSV para popular o lote (Batch)
            while ((linha = csvReader.readNext()) != null) {
                // Verificação básica de integridade da linha
                if (linha.length >= 7) {
                    // Conversão de tipos: String do CSV para tipos fortemente tipados do SQL
                    // Nota: BigDecimal é usado para evitar imprecisões de ponto flutuante em valores monetários
                    try {
                        Object[] args = new Object[]{
                                Date.valueOf(linha[0]),             // Conversão: String -> SQL Date
                                linha[1],
                                linha[2],
                                linha[3],
                                new BigDecimal(linha[4]),           // Conversão: String -> BigDecimal
                                linha[5],
                                linha[6]
                        };
                        loteArgs.add(args);
                        totalProcessado++;

                    } catch (Exception e) {
                        log.warn("Erro de conversão na linha: {} | Erro: {}", String.join(",", linha), e.getMessage());
                    }

                    // 2. Dispara o lote quando atinge o tamanho definido (500)
                    if (loteArgs.size() == TAMANHO_LOTE) {
                        jdbcTemplate.batchUpdate(sql, loteArgs);
                        loteArgs.clear(); // Limpa a memória para o próximo lote
                        log.info("Processados {} registros...", totalProcessado);
                    }
                }
            }

            // 3. Grava o último lote (que sobrou e não completou 500)
            if (!loteArgs.isEmpty()) {
                jdbcTemplate.batchUpdate(sql, loteArgs);
                log.info("Último lote gravado.");
            }

            log.info("SUCESSO: Importação concluída! Total de registros: {}", totalProcessado);

        } catch (Exception e) {
            log.error("Erro fatal na importação para o banco", e);
        }
    }
}