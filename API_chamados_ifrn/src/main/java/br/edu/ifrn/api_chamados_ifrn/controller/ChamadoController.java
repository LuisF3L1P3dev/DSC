package br.edu.ifrn.api_chamados_ifrn.controller;

import br.edu.ifrn.api_chamados_ifrn.config.UsuarioAutenticado;
import br.edu.ifrn.api_chamados_ifrn.dto.ChamadoRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.ChamadoDetalheResponse;
import br.edu.ifrn.api_chamados_ifrn.dto.ChamadoFiltro;
import br.edu.ifrn.api_chamados_ifrn.dto.ChamadoResponse;
import br.edu.ifrn.api_chamados_ifrn.dto.PaginaResponse;
import br.edu.ifrn.api_chamados_ifrn.dto.InteracaoRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.InteracaoResponse;
import br.edu.ifrn.api_chamados_ifrn.dto.ResolverChamadoRequest;
import br.edu.ifrn.api_chamados_ifrn.service.ChamadoService;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/chamados")
public class ChamadoController {

    private final ChamadoService chamadoService;

    public ChamadoController(ChamadoService chamadoService) {
        this.chamadoService = chamadoService;
    }

    @PostMapping
    public ResponseEntity<ChamadoResponse> abrir(@Valid @RequestBody ChamadoRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        ChamadoResponse resposta = chamadoService.abrir(request, UsuarioAutenticado.doJwt(jwt).id());
        return ResponseEntity.created(URI.create("/chamados/" + resposta.id())).body(resposta);
    }

    @PatchMapping("/{id}/assumir")
    public ChamadoResponse assumir(@PathVariable("id") Long id, @AuthenticationPrincipal Jwt jwt) {
        return chamadoService.assumir(id, UsuarioAutenticado.doJwt(jwt).id());
    }

    @PatchMapping("/{id}/resolver")
    public ChamadoResponse resolver(@PathVariable("id") Long id,
            @Valid @RequestBody ResolverChamadoRequest request, @AuthenticationPrincipal Jwt jwt) {
        return chamadoService.resolver(id, request, UsuarioAutenticado.doJwt(jwt).id());
    }

    @PatchMapping("/{id}/cancelar")
    public ChamadoResponse cancelar(@PathVariable("id") Long id,
            @AuthenticationPrincipal Jwt jwt) {
        return chamadoService.cancelar(id, UsuarioAutenticado.doJwt(jwt).id());
    }

    @PostMapping("/{id}/interacoes")
    public ResponseEntity<InteracaoResponse> registrarInteracao(@PathVariable("id") Long id,
            @Valid @RequestBody InteracaoRequest request, @AuthenticationPrincipal Jwt jwt) {
        InteracaoResponse resposta = chamadoService.registrarInteracao(id, request, UsuarioAutenticado.doJwt(jwt).id());
        return ResponseEntity.status(HttpStatus.CREATED).body(resposta);
    }

    @GetMapping
    public PaginaResponse<ChamadoResponse> listar(
            @Valid @ModelAttribute ChamadoFiltro filtro,
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 10, sort = "dataAbertura", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return PaginaResponse.de(chamadoService.listar(filtro, pageable, UsuarioAutenticado.doJwt(jwt)));
    }

    @GetMapping("/{id}")
    public ChamadoDetalheResponse buscar(@PathVariable("id") Long id, @AuthenticationPrincipal Jwt jwt) {
        return chamadoService.buscarPorId(id, UsuarioAutenticado.doJwt(jwt));
    }
}
