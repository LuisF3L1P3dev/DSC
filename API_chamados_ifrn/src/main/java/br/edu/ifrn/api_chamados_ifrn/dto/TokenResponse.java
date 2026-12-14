package br.edu.ifrn.api_chamados_ifrn.dto;

import java.time.Instant;

public record TokenResponse(String token, String tipo, Instant expiraEm) {
}
