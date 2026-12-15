package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.empresas.dto.EmpresaResponse;
import com.insutec.gestao_estagios.empresas.dto.RegistrarEmpresaRequest;
import com.insutec.gestao_estagios.empresas.entity.ConviteEmpresa;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.eventos.EmpresaRegistada;
import com.insutec.gestao_estagios.empresas.repository.ConviteEmpresaRepository;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.identity.dto.AtivarContaRequest;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.PoliticaSenha;
import com.insutec.gestao_estagios.shared.validacao.Telefone;
import com.insutec.gestao_estagios.shared.validacao.Texto;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;

import static com.insutec.gestao_estagios.empresas.service.ContaResponsavelEmpresa.normalizarEmail;

/** O que a empresa faz sozinha: registar-se na página pública e ativar a conta pelo convite. */
@Service
public class RegistoEmpresaService {

    /** Sem estado: a regra da senha forte (spec 2026-11-20). */
    private final PoliticaSenha politica = new PoliticaSenha();

    private final EmpresaRepository empresas;
    private final UsuarioRepository usuarios;
    private final ConviteEmpresaRepository convites;
    private final PasswordEncoder passwordEncoder;
    private final ContaResponsavelEmpresa contas;
    private final RespostasEmpresa respostas;
    private final ApplicationEventPublisher eventos;

    public RegistoEmpresaService(EmpresaRepository empresas, UsuarioRepository usuarios,
                                 ConviteEmpresaRepository convites, PasswordEncoder passwordEncoder,
                                 ContaResponsavelEmpresa contas, RespostasEmpresa respostas,
                                 ApplicationEventPublisher eventos) {
        this.empresas = empresas;
        this.usuarios = usuarios;
        this.convites = convites;
        this.passwordEncoder = passwordEncoder;
        this.contas = contas;
        this.respostas = respostas;
        this.eventos = eventos;
    }

    /** A conta da empresa nasce aqui, com a senha que ela escolheu, mas inativa até a aprovação (2026-12-04). */
    @Transactional
    public EmpresaResponse registarEmpresa(RegistrarEmpresaRequest request) {
        String nif = Nif.de(request.nif());
        String email = normalizarEmail(request.emailContacto());

        // Uma empresa que já estava registada como EXTERNA (de um estágio externo) passa a candidata a parceira.
        Empresa externa = empresas.findByNif(nif)
                .filter(e -> e.getEstadoAprovacao() == EstadoAprovacaoEmpresa.EXTERNA)
                .orElse(null);

        if (empresas.existsByEmailContacto(email)
                && (externa == null || !email.equalsIgnoreCase(externa.getEmailContacto()))) {
            throw new RecursoDuplicadoException("Já existe uma empresa com este email.");
        }
        if (externa == null && empresas.existsByNif(nif)) {
            throw new RecursoDuplicadoException("Já existe uma empresa com este NIF.");
        }
        if (usuarios.findByEmail(email).isPresent()) {
            throw new RecursoDuplicadoException("O email de contacto já está associado a outra conta.");
        }
        politica.exigir(request.senha(), PoliticaSenha.MINIMO, request.nome().trim(), email);

        Empresa empresa = externa == null ? new Empresa() : externa;
        empresa.setNome(request.nome().trim());
        empresa.setNif(nif);
        empresa.setEmailContacto(email);
        empresa.setTelefone(Telefone.normalizar(request.telefone()));
        empresa.setEndereco(Texto.opcional(request.endereco()));
        empresa.setSetorAtividade(Texto.opcional(request.setorAtividade()));
        empresa.setDescricao(Texto.opcional(request.descricao()));
        empresa.setEstadoAprovacao(EstadoAprovacaoEmpresa.PENDENTE);
        // Estado administrativo da empresa; não dá, por si só, acesso ao sistema.
        empresa.setContaAtiva(false);
        empresa.setAprovadaPor(null);
        empresa.setAprovadaEm(null);
        empresa.setUsuarioResponsavel(contas.criar(empresa, request.senha()));

        try {
            Empresa guardada = empresas.saveAndFlush(empresa);
            eventos.publishEvent(new EmpresaRegistada(guardada.getId()));
            return respostas.de(guardada);
        } catch (DataIntegrityViolationException ex) {
            throw new RecursoDuplicadoException("Já existe uma empresa com estes dados.");
        }
    }

    /** A empresa aprovada sem senha (registos antigos) define-a pelo link do convite. */
    @Transactional
    public void ativarContaPrimeiroAcesso(AtivarContaRequest request) {
        if (request.token() == null || request.token().isBlank()) {
            throw new RegraNegocioException("O token de ativação é obrigatório.");
        }
        ConviteEmpresa convite = convites.findByToken(request.token().trim())
                .orElseThrow(() -> new RegraNegocioException("Token de ativação inválido ou já utilizado."));

        if (!convite.getDataExpiracao().isAfter(ZonedDateTime.now(ConvitesEmpresa.FUSO_ANGOLA))) {
            throw new RegraNegocioException("O link de ativação expirou. Solicite um novo convite.");
        }

        Empresa empresa = convite.getEmpresa();
        if (empresa.getEstadoAprovacao() != EstadoAprovacaoEmpresa.APROVADA) {
            throw new RegraNegocioException("A empresa não está aprovada.");
        }
        if (!Boolean.TRUE.equals(empresa.getContaAtiva())) {
            throw new RegraNegocioException("A conta empresarial encontra-se desativada.");
        }

        Usuario responsavel = empresa.getUsuarioResponsavel();
        if (responsavel == null) {
            throw new RegraNegocioException("A empresa não possui uma conta responsável.");
        }
        if (!ContaResponsavelEmpresa.ehEmpresa(responsavel)) {
            throw new RegraNegocioException("A conta não possui o papel EMPRESA.");
        }
        // Não permitir que um convite antigo altere uma conta ativa.
        if (Boolean.TRUE.equals(responsavel.getContaAtiva())) {
            throw new RegraNegocioException("Esta conta já foi ativada. Inicie sessão.");
        }

        politica.exigir(request.definirSenha(), PoliticaSenha.MINIMO,
                responsavel.getNomeCompleto(), responsavel.getEmail());
        responsavel.setHashSenha(passwordEncoder.encode(request.definirSenha()));
        responsavel.setContaNaoBloqueada(true);
        responsavel.setContaAtiva(true);
        responsavel.setAlteracaoSenhaObrigatoria(false);
        usuarios.save(responsavel);

        // Na mesma transação da ativação: se houver rollback, as duas são revertidas.
        convites.delete(convite);
    }
}
