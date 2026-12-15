package com.insutec.gestao_estagios.identity.controller;

import com.insutec.gestao_estagios.notificacao.service.EntregaCredenciais;
import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.identity.dto.ContaResumoResponse;
import com.insutec.gestao_estagios.identity.dto.CriarContaRequest;
import com.insutec.gestao_estagios.identity.dto.SenhaRepostaResponse;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.identity.service.GestaoContasService;
import com.insutec.gestao_estagios.identity.service.RedefinicaoSenhaService;
import com.insutec.gestao_estagios.identity.dto.EmailPendenteResponse;
import com.insutec.gestao_estagios.identity.dto.PedidoEmailRequest;
import com.insutec.gestao_estagios.identity.service.AlteracaoEmailService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final EntregaCredenciais entrega;

    private final ContaService contaService;
    private final GestaoContasService gestaoContas;
    private final RedefinicaoSenhaService redefinicao;
    private final AlteracaoEmailService alteracaoEmail;

    public UsuarioController(EntregaCredenciais entrega, ContaService contaService, GestaoContasService gestaoContas,
                             RedefinicaoSenhaService redefinicao, AlteracaoEmailService alteracaoEmail) {
        this.redefinicao = redefinicao;
        this.alteracaoEmail = alteracaoEmail;
        this.entrega = entrega;
        this.contaService = contaService;
        this.gestaoContas = gestaoContas;
    }

    /** Todas as contas, com filtros opcionais por papel, termo (nome/email) e estado. */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Page<ContaResumoResponse> listar(@RequestParam(required = false) String papel,
                                            @RequestParam(required = false) String termo,
                                            @RequestParam(required = false) Boolean ativa,
                                            @PageableDefault(size = 20) Pageable pageable) {
        return gestaoContas.listar(papel, termo, ativa, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ContaResumoResponse obter(@PathVariable Long id) {
        return gestaoContas.obter(id);
    }

    @PatchMapping("/{id}/ativar")
    @PreAuthorize("hasRole('ADMIN')")
    public ContaResumoResponse ativar(@PathVariable Long id, Authentication autenticacao) {
        return gestaoContas.definirAtiva(id, true, autenticacao);
    }

    @PatchMapping("/{id}/desativar")
    @PreAuthorize("hasRole('ADMIN')")
    public ContaResumoResponse desativar(@PathVariable Long id, Authentication autenticacao) {
        return gestaoContas.definirAtiva(id, false, autenticacao);
    }

    /**
     * Cria outro administrador. A senha temporária vai por email (ou aparece na resposta se o email falhar);
     * no primeiro acesso o dono escolhe uma senha de 12 ou mais caracteres.
     */
    @PostMapping("/admin")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ContaCriadaResponse criarAdmin(
            @Valid @RequestBody CriarContaRequest request,
            Authentication autenticacao) {

        ContaService.ContaCriada criada = contaService.criarConta(new ContaService.NovaConta(
                request.nomeCompleto(), request.email(), "ADMIN",
                contaService.instituicaoDoAutor(autenticacao)));

        ContaCriadaResponse resposta = ContaCriadaResponse.de(criada, "ADMIN");
        return resposta.entregue(entrega.senha(resposta.email(), resposta.nomeCompleto(), resposta.senhaTemporaria()));
    }

    /** Cria uma conta da coordenação de estágios (papel INSTITUICAO). */
    @PostMapping("/instituicao")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ContaCriadaResponse criarContaInstituicao(
            @Valid @RequestBody CriarContaRequest request,
            Authentication autenticacao) {

        ContaService.ContaCriada criada = contaService.criarConta(new ContaService.NovaConta(
                request.nomeCompleto(), request.email(), "INSTITUICAO",
                contaService.instituicaoDoAutor(autenticacao)));

        ContaCriadaResponse resposta = ContaCriadaResponse.de(criada, "INSTITUICAO");
        return resposta.entregue(entrega.senha(resposta.email(), resposta.nomeCompleto(), resposta.senhaTemporaria()));
    }

    /** Quem gere a conta pede a mudança do email de entrada (confirmada por link; spec 2026-11-21). */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO', 'EMPRESA')")
    @PostMapping("/{id}/email")
    public EmailPendenteResponse pedirEmail(
            @PathVariable Long id, @jakarta.validation.Valid @RequestBody PedidoEmailRequest r,
            org.springframework.security.core.Authentication autor) {
        return alteracaoEmail.pedir(id, r.emailNovo(), autor);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO', 'EMPRESA')")
    @DeleteMapping("/{id}/email")
    public org.springframework.http.ResponseEntity<Void> cancelarEmail(@PathVariable Long id,
                                                                       org.springframework.security.core.Authentication autor) {
        alteracaoEmail.cancelar(id, autor);
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/repor-senha")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public SenhaRepostaResponse reporSenha(
            @PathVariable Long id,
            Authentication autenticacao) {

        // A senha de um ADMIN nunca aparece a quem a repõe: o dono recebe um link por email.
        if (redefinicao.ehAdmin(id)) {
            return redefinicao.pedir(id, autenticacao);
        }
        String senha = contaService.reporSenha(id, autenticacao);
        return new SenhaRepostaResponse(id, senha).entregue(entrega.senhaReposta(id, senha));
    }
}
