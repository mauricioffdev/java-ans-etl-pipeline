DROP TABLE IF EXISTS demonstracoes_financeiras;

CREATE TABLE demonstracoes_financeiras (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    data_referencia DATE NOT NULL,
    reg_ans VARCHAR(20) NOT NULL,
    cd_conta_contabil VARCHAR(50) NOT NULL,
    descricao VARCHAR(255) NOT NULL,
    valor_saldo DECIMAL(18, 2) NOT NULL,
    razao_social VARCHAR(255),
    cnpj VARCHAR(20),
    INDEX idx_data (data_referencia),
    INDEX idx_reg_ans (reg_ans)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;