-- QUERY 1: As 10 operadoras com maiores despesas no ÚLTIMO TRIMESTRE (Exemplo: 2025-07-01 a 2025-09-30)
SELECT
    razao_social,
    reg_ans,
    SUM(valor_saldo) AS total_despesas
FROM
    demonstracoes_financeiras
WHERE
    data_referencia BETWEEN '2025-07-01' AND '2025-09-30'
GROUP BY
    razao_social, reg_ans
ORDER BY
    total_despesas DESC
LIMIT 10;

-- QUERY 2: As 10 operadoras com maiores despesas no ÚLTIMO ANO (2025 completo)
SELECT
    razao_social,
    cnpj,
    SUM(valor_saldo) AS total_despesas_anual
FROM
    demonstracoes_financeiras
WHERE
    data_referencia BETWEEN '2025-01-01' AND '2025-12-31'
GROUP BY
    razao_social, cnpj
ORDER BY
    total_despesas_anual DESC
LIMIT 10;