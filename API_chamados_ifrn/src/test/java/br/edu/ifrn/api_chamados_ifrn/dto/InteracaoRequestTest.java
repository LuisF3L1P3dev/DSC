package br.edu.ifrn.api_chamados_ifrn.dto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

class InteracaoRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void aceitaTextoPreenchido() {
        InteracaoRequest request = new InteracaoRequest("Vou verificar o equipamento.");

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void rejeitaTextoAusenteOuEmBranco() {
        InteracaoRequest semTexto = new InteracaoRequest(null);
        InteracaoRequest textoEmBranco = new InteracaoRequest("   ");

        assertThat(validator.validate(semTexto))
                .extracting(violacao -> violacao.getPropertyPath().toString())
                .contains("texto");
        assertThat(validator.validate(textoEmBranco))
                .extracting(violacao -> violacao.getPropertyPath().toString())
                .contains("texto");
    }

}
