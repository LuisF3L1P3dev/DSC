package br.edu.ifrn.api_chamados_ifrn.dto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

class ResolverChamadoRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void aceitaSolucaoPreenchida() {
        ResolverChamadoRequest request = new ResolverChamadoRequest("Substituição do cabo de rede.");

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void rejeitaSolucaoAusenteOuEmBranco() {
        ResolverChamadoRequest semSolucao = new ResolverChamadoRequest(null);
        ResolverChamadoRequest solucaoEmBranco = new ResolverChamadoRequest("   ");

        assertThat(validator.validate(semSolucao))
                .extracting(violacao -> violacao.getPropertyPath().toString())
                .contains("solucao");
        assertThat(validator.validate(solucaoEmBranco))
                .extracting(violacao -> violacao.getPropertyPath().toString())
                .contains("solucao");
    }
}
