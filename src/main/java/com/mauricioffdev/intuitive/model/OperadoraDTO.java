package com.mauricioffdev.intuitive.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Classe DTO (Data Transfer Object) para representar os dados básicos
 * de uma Operadora de Saúde lidos do arquivo CSV de cadastro.
 *
 * Usamos Lombok (@Data) para evitar boilerplate de Getters/Setters.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class OperadoraDTO {
    private String registroAns; // Chave primária de ligação
    private String cnpj;
    private String razaoSocial;
}