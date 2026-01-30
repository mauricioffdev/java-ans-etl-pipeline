package com.mauricioffdev.intuitive.etl;

import com.mauricioffdev.intuitive.model.OperadoraDTO;
import com.opencsv.CSVParser;
import com.opencsv.CSVParserBuilder;
import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
public class CadopService {

    private static final String URL_CADOP = "https://www.gov.br/ans/pt-br/arquivos/assuntos/prestadores/operadoras/relatorio-cadop.csv";
    // Nome do arquivo que você salvou na raiz do projeto
    private static final String ARQUIVO_LOCAL_BACKUP = "relatorio-cadop.csv";

    public Map<String, OperadoraDTO> carregarDadosCadastrais() {
        log.info("Iniciando carga de operadoras...");
        Map<String, OperadoraDTO> mapaOperadoras = new HashMap<>();

        boolean sucessoInternet = false;

        // TENTATIVA 1: INTERNET
        try {
            InputStream inputOnline = abrirConexaoInternet();
            if (inputOnline != null) {
                log.info("Fonte de dados: INTERNET (ANS Gov)");
                processarStreamCsv(inputOnline, mapaOperadoras);
                sucessoInternet = true;
            }
        } catch (Exception e) {
            log.warn("Falha ao baixar da Internet (bloqueio ou erro de rede). Iniciando Plano B...");
        }

        // TENTATIVA 2: ARQUIVO LOCAL (FALLBACK)
        if (!sucessoInternet || mapaOperadoras.isEmpty()) {
            try (InputStream inputLocal = Files.newInputStream(Path.of(ARQUIVO_LOCAL_BACKUP))) {
                log.info("Fonte de dados: ARQUIVO LOCAL DE BACKUP ({})", ARQUIVO_LOCAL_BACKUP);
                processarStreamCsv(inputLocal, mapaOperadoras);
            } catch (IOException e) {
                log.error("ERRO CRÍTICO: Não foi possível carregar nem da internet nem do arquivo local 'relatorio-cadop.csv'. Verifique se o arquivo está na raiz.", e);
            }
        }

        log.info("Carga finalizada. Total de operadoras em memória: {}", mapaOperadoras.size());

        // LOG DE VERIFICAÇÃO: Imprime um exemplo para termos certeza que carregou
        if (!mapaOperadoras.isEmpty()) {
            String idExemplo = mapaOperadoras.keySet().iterator().next();
            log.info("CHECK INTEGRIDADE: ID '{}' pertence a '{}'", idExemplo, mapaOperadoras.get(idExemplo).getRazaoSocial());
        }

        return mapaOperadoras;
    }

    private InputStream abrirConexaoInternet() throws IOException {
        URL url = new URL(URL_CADOP);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("GET");
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36");
        connection.setConnectTimeout(3000); // Timeout rápido (3s) para não travar o boot
        connection.setReadTimeout(3000);

        if (connection.getResponseCode() == 200) {
            return connection.getInputStream();
        }
        return null;
    }

    private void processarStreamCsv(InputStream inputStream, Map<String, OperadoraDTO> mapa) throws IOException {
        // Ajuste para UTF-8 para ler o arquivo baixado manualmente sem erros de acento
        try (InputStreamReader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {

            CSVParser parser = new CSVParserBuilder().withSeparator(';').build();
            CSVReader csvReader = new CSVReaderBuilder(reader)
                    .withCSVParser(parser)
                    .withSkipLines(3) // Pula as 3 linhas de cabeçalho da ANS
                    .build();

            String[] linha;
            while ((linha = csvReader.readNext()) != null) {
                if (linha.length >= 3) {
                    // LIMPEZA CRÍTICA: Remove aspas e espaços
                    String regAns = linha[0].replace("\"", "").trim();
                    String cnpj = linha[1].replace("\"", "").trim();
                    String razaoSocial = linha[2].replace("\"", "").trim();

                    if (!regAns.isEmpty() && !regAns.equalsIgnoreCase("Registro ANS")) {
                        mapa.put(regAns, new OperadoraDTO(regAns, cnpj, razaoSocial));
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Erro parcial ao ler CSV: " + e.getMessage());
        }
    }
}