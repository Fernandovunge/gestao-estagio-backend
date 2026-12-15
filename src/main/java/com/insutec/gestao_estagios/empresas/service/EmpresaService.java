package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.empresas.dto.AtualizarEmpresaRequest;
import com.insutec.gestao_estagios.empresas.dto.EmpresaResponse;
import com.insutec.gestao_estagios.empresas.dto.MinhaEmpresaRequest;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.validacao.Telefone;
import com.insutec.gestao_estagios.shared.validacao.Texto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.insutec.gestao_estagios.empresas.service.ContaResponsavelEmpresa.aguardaAtivacao;
import static com.insutec.gestao_estagios.empresas.service.ContaResponsavelEmpresa.emailDeEntradaEmUso;
import static com.insutec.gestao_estagios.empresas.service.ContaResponsavelEmpresa.normalizarEmail;

/**
 * A ficha das empresas: consultar e editar. O registo está em {@link RegistoEmpresaService} e as decisões do
 * administrador (aprovar, rejeitar, ativar...) em {@link AprovacaoEmpresaService}.
 */
@Service
public class EmpresaService {

    private final EmpresaRepository empresas;
    private final EmpresaAtual empresaAtual;
    private final ContaResponsavelEmpresa contas;
    private final ConvitesEmpresa convites;
    private final RespostasEmpresa respostas;

    public EmpresaService(EmpresaRepository empresas, EmpresaAtual empresaAtual, ContaResponsavelEmpresa contas,
                          ConvitesEmpresa convites, RespostasEmpresa respostas) {
        this.empresas = empresas;
        this.empresaAtual = empresaAtual;
        this.contas = contas;
        this.convites = convites;
        this.respostas = respostas;
    }

    /** As empresas dos estágios externos e a da instituição (estágios internos) não são parceiras. */
    @Transactional(readOnly = true)
    public Page<EmpresaResponse> listarEmpresas(Pageable pageable) {
        return respostas.pagina(empresas.findByEstadoAprovacaoNotIn(
                List.of(EstadoAprovacaoEmpresa.EXTERNA, EstadoAprovacaoEmpresa.INTERNA), pageable));
    }

    /** Sem as empresas dos estágios externos, como em listarEmpresas. */
    @Transactional(readOnly = true)
    public Page<EmpresaResponse> pesquisarEmpresas(String termo, Pageable pageable) {
        if (termo == null || termo.isBlank()) {
            return listarEmpresas(pageable);
        }
        return respostas.pagina(empresas.pesquisarParceiras(termo.trim(), pageable));
    }

    @Transactional(readOnly = true)
    public Page<EmpresaResponse> listarPorEstado(EstadoAprovacaoEmpresa estado, Pageable pageable) {
        return respostas.pagina(empresas.findByEstadoAprovacao(estado, pageable));
    }

    @Transactional(readOnly = true)
    public EmpresaResponse obterPorId(Long id) {
        return respostas.de(obter(id));
    }

    /** Quem gere as empresas edita a ficha toda, incluindo o nome e o email. */
    @Transactional
    public EmpresaResponse atualizarEmpresa(Long id, AtualizarEmpresaRequest request) {
        Empresa empresa = obter(id);
        String emailAntigo = empresa.getEmailContacto();
        String novoEmail = normalizarEmail(request.emailContacto());
        boolean emailAlterado = !novoEmail.equalsIgnoreCase(emailAntigo);

        if (emailAlterado && emailDeEntradaEmUso(empresa, emailAntigo)) {
            // spec 2026-11-21: o email de entrada de uma conta ativa só muda pelo pedido confirmado por link.
            throw new RegraNegocioException("O email de uma empresa com conta muda pelo pedido de alteração de email.");
        }
        if (emailAlterado) {
            contas.sincronizarEmail(empresa, emailAntigo, novoEmail);
        }

        empresa.setNome(request.nome().trim());
        empresa.setEmailContacto(novoEmail);
        empresa.setTelefone(Telefone.normalizar(request.telefone()));
        empresa.setLocalidade(Texto.opcional(request.localidade()));
        empresa.setRepresentanteNome(Texto.opcional(request.representanteNome()));
        empresa.setRepresentanteCargo(Texto.opcional(request.representanteCargo()));
        empresa.setWebsite(Texto.opcional(request.website()));
        empresa.setEndereco(Texto.opcional(request.endereco()));
        empresa.setSetorAtividade(Texto.opcional(request.setorAtividade()));
        empresa.setDescricao(Texto.opcional(request.descricao()));
        Empresa guardada = empresas.save(empresa);

        // Se a conta ainda não foi ativada, o convite antigo foi gerado para o email anterior: deixa de valer.
        // A conta responsável já existe (o email foi sincronizado acima), por isso não se cria outra.
        // O administrador gera o novo link com reenviarConvite.
        if (emailAlterado && aguardaAtivacao(guardada)) {
            convites.apagar(guardada);
        }
        return respostas.de(guardada);
    }

    /** A ficha da própria empresa (spec 2026-11-21). */
    @Transactional(readOnly = true)
    public EmpresaResponse minha(Authentication autor) {
        return respostas.de(empresaAtual.obter(autor));
    }

    /** A empresa edita a sua ficha; nome, NIF e email ficam com quem a gere. */
    @Transactional
    public EmpresaResponse editarMinha(MinhaEmpresaRequest r, Authentication autor) {
        Empresa empresa = empresaAtual.obter(autor);
        empresa.setTelefone(Telefone.normalizar(r.telefone()));
        empresa.setEndereco(Texto.opcional(r.endereco()));
        empresa.setLocalidade(Texto.opcional(r.localidade()));
        empresa.setWebsite(Texto.opcional(r.website()));
        empresa.setRepresentanteNome(Texto.opcional(r.representanteNome()));
        empresa.setRepresentanteCargo(Texto.opcional(r.representanteCargo()));
        empresa.setSetorAtividade(Texto.opcional(r.setorAtividade()));
        empresa.setDescricao(Texto.opcional(r.descricao()));
        return respostas.de(empresas.save(empresa));
    }

    private Empresa obter(Long id) {
        return empresas.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Empresa não encontrada."));
    }
}
