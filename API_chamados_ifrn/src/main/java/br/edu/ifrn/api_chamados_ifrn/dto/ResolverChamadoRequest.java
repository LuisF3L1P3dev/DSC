package br.edu.ifrn.api_chamados_ifrn.dto;

import jakarta.validation.constraints.NotBlank;

public record ResolverChamadoRequest(
        @NotBlank(message = "A solução é obrigatória.")
        String solucao) {
}
