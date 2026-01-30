package com.mauricioffdev.intuitive.etl;

import com.mauricioffdev.intuitive.model.OperadoraDTO;
import com.opencsv.CSVParser;
import com.opencsv.CSVParserBuilder;
import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import com.opencsv.CSVWriter;
import com.opencsv.exceptions.CsvValidationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Serviço responsável pelo processamento pesado (ETL) dos arquivos da ANS.
 * Realiza Download -> Descompactação em Stream -> Filtragem -> Enriquecimento -> Escrita.
 */
@Slf4j
@Service
public class AnsFileProcessor {

    @Autowired
    private CadopService cadopService;

    // Constante ajustada para o que vamos escrever no arquivo final
    private static final String DESCRICAO_SUBSTITUTA = "Eventos de Assistência a Saúde";
    private static final String ARQUIVO_SAIDA = "dados_consolidados.csv";

    public void processarMultiplosZips(List<String> links) {

        log.info("Carregando dados cadastrais para Hash Join...");
        Map<String, OperadoraDTO> mapaOperadoras = cadopService.carregarDadosCadastrais();

        try {
            Files.deleteIfExists(Path.of(ARQUIVO_SAIDA));
            log.info("Arquivo antigo removido. Iniciando geração: {}", ARQUIVO_SAIDA);
        } catch (IOException e) {
            log.error("Erro ao limpar arquivo antigo", e);
        }

        try (BufferedWriter writer = Files.newBufferedWriter(Path.of(ARQUIVO_SAIDA), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
             CSVWriter csvWriter = new CSVWriter(writer)) {

            String[] headerFinal = {"DATA", "REG_ANS", "CD_CONTA_CONTABIL", "DESCRICAO", "VL_SALDO_FINAL", "RAZAO_SOCIAL", "CNPJ"};
            csvWriter.writeNext(headerFinal);

            for (String link : links) {
                processarZipIndividual(link, csvWriter, mapaOperadoras);
            }

            log.info("ETL Concluído com Sucesso! Arquivo gerado: {}", ARQUIVO_SAIDA);

        } catch (IOException e) {
            log.error("Erro fatal ao escrever arquivo consolidado", e);
        }
    }

    private void processarZipIndividual(String urlLink, CSVWriter csvWriter, Map<String, OperadoraDTO> mapaOperadoras) {
        log.info("Baixando e processando (Stream): {}", urlLink);

        try (InputStream in = new URL(urlLink).openStream();
             BufferedInputStream bis = new BufferedInputStream(in);
             ZipInputStream zis = new ZipInputStream(bis)) {

            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (!entry.isDirectory() && entry.getName().toLowerCase().endsWith(".csv")) {
                    log.info("Processando arquivo interno: {}", entry.getName());
                    filtrarEnriquecerEscrever(zis, csvWriter, mapaOperadoras);
                }
            }

        } catch (Exception e) {
            log.error("Erro ao processar o arquivo {}: {}", urlLink, e.getMessage());
        }
    }

    private void filtrarEnriquecerEscrever(InputStream inputStream, CSVWriter csvWriter, Map<String, OperadoraDTO> mapaOperadoras) throws IOException, CsvValidationException {
        InputStreamReader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8);

        CSVParser parser = new CSVParserBuilder().withSeparator(';').withIgnoreQuotations(true).build();
        CSVReader csvReader = new CSVReaderBuilder(reader).withCSVParser(parser).build();

        csvReader.readNext(); // Pula cabeçalho

        String[] linha;

        while ((linha = csvReader.readNext()) != null) {
            if (linha.length > 3) {
                String descricaoOriginal = linha[3];

                // Filtro "blindado" (ignora maiúsculas e parte do texto)
                if (descricaoOriginal != null && descricaoOriginal.toUpperCase().contains("SINISTROS CONHECIDOS OU AVISADOS")) {

                    // Remove aspas do ID para bater com o Map de operadoras
                    String regAns = linha[1].replace("\"", "").trim();

                    // ENRIQUECIMENTO
                    String razaoSocial = "N/A";
                    String cnpj = "N/A";

                    if (mapaOperadoras.containsKey(regAns)) {
                        OperadoraDTO op = mapaOperadoras.get(regAns);
                        razaoSocial = op.getRazaoSocial();
                        cnpj = op.getCnpj();
                    } else {
                        // LOG EXTRA: Se falhar, avisa no console pra gente saber qual ID não achou
                        // log.warn("Operadora não encontrada no cadastro: {}", regAns);
                    }

                    String[] linhaFinal = {
                            linha[0],               // DATA
                            regAns,                 // REG_ANS (Limpo)
                            linha[2],               // CD_CONTA
                            DESCRICAO_SUBSTITUTA,   // DESCRICAO NOVA
                            linha[5],               // VL_SALDO_FINAL
                            razaoSocial,            // RAZAO_SOCIAL
                            cnpj                    // CNPJ
                    };

                    csvWriter.writeNext(linhaFinal);
                }
            }
        }
    }
}