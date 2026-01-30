# Módulo ETL - Crawler da ANS

## 1. Estratégia de Extração de Links
O objetivo desta etapa é identificar automaticamente as URLs dos arquivos `.zip`   
contendo as Demonstrações Contábeis dos últimos trimestres.

### Decisões Técnicas e Trade-offs

#### A. Uso da Biblioteca Jsoup
* **Decisão:** Utilizei a biblioteca `Jsoup` para realizar o parsing do HTML do diretório FTP da ANS.
* **Justificativa:** A estrutura do diretório da ANS é uma página HTML simples.   
Tentar extrair links usando `Regex` ou manipulação de `String` seria frágil e propenso a erros.   
O Jsoup oferece uma API robusta (seletores CSS) que garante a extração correta dos atributos `href`,   
mesmo se houver mudanças na formatação do HTML.

#### B. Definição do Escopo de Busca (Anos)
* **Decisão:** O crawler verifica explicitamente as pastas dos anos de **2024** e **2025**.
* **Justificativa (KISS/YAGNI):** Para atender ao requisito do teste ("últimos 3 trimestres"),   
não é necessário implementar um algoritmo complexo de descoberta de datas históricas.   
Focar nos anos corrente e anterior é suficiente, performático e reduz a complexidade do código,   
facilitando a leitura e manutenção.

#### C. Lógica de Seleção dos Arquivos
* **Algoritmo:**
    1.  O sistema itera sobre as pastas dos anos definidos.
    2.  Utiliza `try-catch` individual por pasta para garantir resiliência   
  (se a pasta de 2025 ainda não existir ou falhar, o sistema continua processando 2024).
    3.  Coleta todos os links `.zip`.
    4.  Aplica uma ordenação reversa (`Collections.reverseOrder()`) na lista de URLs.
    5.  Seleciona os **Top 3** itens.
* **Por que Ordenação Reversa?** A ANS nomeia os arquivos de forma padronizada   
(ex: `1T2024.zip`, `2T2024.zip`).   
A ordenação alfabética decrescente agrupa naturalmente os arquivos mais recentes   
(anos maiores e trimestres maiores)   
no topo da lista, eliminando a necessidade de lógica complexa de parse de nomes de arquivo neste estágio.

## 2. Processamento e Transformação de Dados (ETL)

Após a identificação dos links, o sistema inicia o pipeline de extração e filtragem.

### Desafios e Soluções

#### A. Manipulação de Grandes Arquivos (Streaming vs Memória)
* **Problema:** Os arquivos descompactados podem chegar a centenas de Megabytes.   
  Carregar o arquivo inteiro na memória (`List<String> allLines`) poderia causar `OutOfMemoryError`   
  em ambientes com recursos limitados (containers ou máquinas de CI/CD).

* **Solução (Stream Processing):** Implementei um pipeline de leitura baseada em Streams (`InputStream`).
    1.  O sistema abre a conexão HTTP.
    2.  Envolve o stream em um `ZipInputStream` (descompactação em tempo real).
    3.  Envolve o resultado em um `CSVReader` (leitura linha a linha).
    4.  Escreve no arquivo final (`BufferedWriter`) apenas as linhas que atendem ao filtro.
* **Resultado:** O consumo de memória RAM permanece baixo e constante (O(1)),   
  independentemente do tamanho do arquivo de entrada.

#### B. Codificação de Caracteres (Encoding)
* **Problema:** Arquivos governamentais brasileiros frequentemente utilizam `ISO-8859-1` (Latin1).   
  Porém, durante os testes de integração, os logs revelaram caracteres corrompidos (`Ã§Ãµ`),   
indicando que a fonte estava, na verdade, em `UTF-8`.
* **Ação:** Ajustei o `InputStreamReader` para forçar a codificação `UTF-8`,   
  garantindo a integridade dos acentos e cedilhas no arquivo final consolidado.

#### C. Robustez no Parsing do CSV
* **Decisão:** Uso da biblioteca `OpenCSV` em vez de `String.split(";")`.
* **Justificativa:** O método `split` nativo do Java falha em casos complexos   
  (ex: quando um campo de texto contém ponto e vírgula dentro de aspas).   
  O `OpenCSV` trata corretamente aspas, escapes e delimitadores, evitando a corrupção dos dados tabulares.

## 3. Enriquecimento de Dados (Data Enrichment)

Nesta etapa, o pipeline cruza os dados financeiros extraídos com os dados cadastrais das operadoras   
(Relatorio_Cadop).

### Decisões Técnicas

#### A. Estratégia de Join (Hash Join em Memória)
* **Desafio:** Precisamos associar cada linha do arquivo financeiro (que pode ter milhões de registros) com os dados da operadora (Razão Social e CNPJ), usando o campo `REG_ANS` como chave.
* **Opções Consideradas:**
    1.  *Nested Loop Join:* Para cada linha financeira, ler o arquivo de operadoras inteiro. (Complexidade O(N*M) -> Inviável/Lento).
    2.  *Database Join:* Importar tudo para o banco e fazer o JOIN via SQL. (Viável, mas adiciona latência de I/O de disco prematura).
    3.  *Hash Join (Escolhida):* Carregar os dados cadastrais (que são pequenos, ~1000 operadoras)   
em um `HashMap<String, Operadora>` na memória e processar o arquivo financeiro via Stream, buscando no mapa em O(1).
* **Justificativa:** O volume de operadoras ativas é pequeno o suficiente para caber na memória RAM   
(alguns Kilobytes). O uso de `HashMap` torna o cruzamento dos dados praticamente   
instantâneo durante a leitura do stream financeiro.

#### B. Transformação de Strings
* **Ação:** Substituição da descrição original ("EVENTOS/ SINISTROS...") por "Eventos de Assistência a Saúde".
* **Motivo:** Simplificação solicitada nos requisitos para melhorar a legibilidade dos dados finais antes da carga no banco.

### Atualização: Resiliência e Encoding (Cadop)

#### D. Estratégia de Fallback (Plano B)
* **Problema:** O servidor da ANS (`gov.br`) apresenta instabilidade e bloqueios frequentes (WAF)   
contra requisições automatizadas, impedindo o download do CSV de operadoras em tempo de execução.
* **Solução:** Implementação de um mecanismo de redundância.
    1.  O sistema tenta baixar o arquivo da URL oficial.
    2.  Em caso de falha (Timeout ou 403 Forbidden), o sistema busca automaticamente um arquivo local   
(`relatorio-cadop.csv`) previamente homologado e embarcado na raiz do projeto.
* **Resultado:** Garante que o ETL não pare mesmo se o site do governo estiver fora do ar.

#### E. Ajuste de Codificação (Encoding)
* **Correção:** Originalmente, preparou-se o parser para `ISO-8859-1` (padrão legado).   
Contudo, ao utilizar o arquivo local baixado manualmente do Portal de Dados Abertos,   
constatou-se que a codificação correta é **UTF-8**. O serviço foi ajustado para `StandardCharsets.UTF_8`   
para garantir a correta renderização de caracteres especiais nas Razões Sociais (ex: "ASSOCIAÇÃO").

# Módulo 3 - Banco de Dados e Carga

## 1. Estratégia de Carga de Dados (Bulk Insert)

O objetivo é persistir os dados do arquivo CSV consolidado (`dados_consolidados.csv`)   
no banco de dados MySQL de forma performática.

### Decisões Técnicas

#### A. JDBC Batch Processing
* **Desafio:** Inserir milhares de registros contábeis no banco de dados.
* **Abordagem Ingênua:** Utilizar `repository.save()` do JPA para cada linha.   
Isso geraria milhares de transações e *round-trips* de rede, tornando o processo extremamente lento (N+1).
* **Solução (Sênior):** Utilização do `JdbcTemplate` com processamento em lote (`batchUpdate`).
    * O sistema acumula registros em memória (buffer).
    * A cada **500 registros** (tamanho do lote), envia um único comando SQL para o banco.
* **Resultado:** Redução drástica na latência de rede e no tempo total de inserção   
(estimativa de ganho de performance de 50x em relação a inserções unitárias).

#### B. Conversão de Tipos
* **Tratamento:** Conversão explícita de `String` (do CSV) para `BigDecimal` (para o banco),   
garantindo a substituição de vírgulas por pontos decimais para compatibilidade com o padrão SQL.

#### C. Consulta de Negócios
Com os dados carregados, as queries foram desenhadas para responder:
1. Quais as 10 operadoras que mais tiveram despesas no último trimestre?
2. Quais as 10 operadoras que mais tiveram despesas no último ano?

# Módulo 4 - Camada de Visualização (Frontend)

## 1. Escolha Tecnológica: Thymeleaf + Bootstrap 5
Para a exibição dos dados, optou-se por uma abordagem **SSR (Server-Side Rendering)**   
utilizando o motor de templates **Thymeleaf**.

### Trade-offs Técnicos
* **Agilidade vs. Complexidade:** Diferente de uma arquitetura Single Page Application (SPA) com React ou Vue,   
o Thymeleaf permite que o frontend seja servido diretamente pelo Spring Boot. Isso reduz a complexidade   
de configuração e o tempo de desenvolvimento, focando na entrega do requisito de visualização.
* **Performance de Renderização:** O SSR entrega o HTML pronto para o navegador, o que é ideal para dashboards de   
consulta simples, garantindo uma renderização inicial rápida sem a necessidade de múltiplas chamadas de API via JavaScript no client-side.
* **UX/UI:** Utilizou-se o **Bootstrap 5 via CDN** para garantir uma interface responsiva e moderna (Mobile First)   
com o mínimo de escrita de CSS personalizado.

## 2. Segurança e Performance na View
* **Limitação de Linhas:** A query inicial foi limitada a 100 registros para evitar travamentos de memória no navegador   
durante a renderização de tabelas massivas.
* **Formatação Monetária:** Utilização de utilitários do Thymeleaf (`#numbers.formatDecimal`)   
para garantir que os valores de "Eventos de Assistência a Saúde" sigam o padrão monetário brasileiro (BRL).

## Interface Web (Frontend)
* **Dashboard:** Visualização em tempo real dos dados processados pelo ETL.
* **Responsividade:** Layout adaptável para dispositivos móveis e desktop.
* **Stack:** Spring MVC + Thymeleaf + Bootstrap 5.