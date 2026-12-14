package br.edu.ifrn.api_chamados_ifrn.dto;

import jakarta.validation.constraints.NotBlank;

public record InteracaoRequest(
        @NotBlank(message = "O texto da interação é obrigatório.")
        String texto) {
}
