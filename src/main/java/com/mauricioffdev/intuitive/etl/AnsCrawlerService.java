package com.mauricioffdev.intuitive.etl;

import lombok.extern.slf4j.Slf4j; // Adicione isso se usar Lombok
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j // Log automático do Lombok (Bem melhor que System.out)
@Service
public class AnsCrawlerService {

    private static final String BASE_URL = "https://dadosabertos.ans.gov.br/FTP/PDA/demonstracoes_contabeis/";

    public List<String> buscarArquivosUltimosTrimestres() throws IOException {
        List<String> todosZips = new ArrayList<>();

        // MELHORIA 1: Dinamismo
        // Pega o ano atual e o anterior automaticamente.
        // Se rodar esse código em 2027, ele funcionará sem mexer no código.
        int anoAtual = LocalDate.now().getYear();
        int anoAnterior = anoAtual - 1;
        String[] anosParaVerificar = {String.valueOf(anoAnterior) + "/", String.valueOf(anoAtual) + "/"};

        for (String ano : anosParaVerificar) {
            String urlAno = BASE_URL + ano;
            log.info("Verificando pasta: {}", urlAno); // Log profissional

            try {
                todosZips.addAll(listarZipsDeUmaPasta(urlAno));
            } catch (Exception e) {
                // Loga como aviso (WARN), pois pode ser que o ano ainda não exista (comum em janeiro)
                log.warn("Não foi possível ler a pasta {}: {}", ano, e.getMessage());
            }
        }

        Collections.sort(todosZips, Collections.reverseOrder());

        List<String> resultados = todosZips.stream().limit(3).collect(Collectors.toList());
        log.info("Total de arquivos selecionados: {}", resultados.size());

        return resultados;
    }

    private List<String> listarZipsDeUmaPasta(String urlPasta) throws IOException {
        Document doc = Jsoup.connect(urlPasta).timeout(10000).get();
        Elements links = doc.select("a[href]");
        List<String> zips = new ArrayList<>();

        for (Element link : links) {
            String href = link.attr("href");
            if (href.toLowerCase().endsWith(".zip")) {
                zips.add(urlPasta + href);
            }
        }
        return zips;
    }
}