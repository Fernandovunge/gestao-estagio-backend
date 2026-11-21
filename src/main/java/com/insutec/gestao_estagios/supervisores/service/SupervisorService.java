package com.insutec.gestao_estagios.supervisores.service;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.identity.dto.SenhaRepostaResponse;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.supervisores.dto.CriarSupervisorRequest;
import com.insutec.gestao_estagios.supervisores.dto.SupervisorResponse;
import com.insutec.gestao_estagios.supervisores.entity.Supervisor;
import com.insutec.gestao_estagios.supervisores.repository.SupervisorRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Supervisores geridos pela empresa. Uma empresa só vê os seus: pedir
 * um supervisor de outra empresa dá 404, para não revelar que existe.
 */
@Service
public class SupervisorService {

    private static final String PAPEL = "SUPERVISOR";

    private final SupervisorRepository supervisorRepository;
    private final UsuarioRepository usuarioRepository;
    private final ContaService contaService;
    private final EmpresaAtual empresaAtual;

    private final com.insutec.gestao_estagios.identity.service.AlteracaoEmailConsulta emailPendente;

    public SupervisorService(SupervisorRepository supervisorRepository,
                             UsuarioRepository usuarioRepository,
                             ContaService contaService,
                             EmpresaAtual empresaAtual,
                             com.insutec.gestao_estagios.identity.service.AlteracaoEmailConsulta emailPendente) {
        this.emailPendente = emailPendente;
        this.supervisorRepository = supervisorRepository;
        this.usuarioRepository = usuarioRepository;
        this.contaService = contaService;
        this.empresaAtual = empresaAtual;
    }

    @Transactional
    public ContaCriadaResponse criar(CriarSupervisorRequest request, Authentication autor) {
        Empresa empresa = empresaAtual.obter(autor);

        ContaService.ContaCriada conta = contaService.criarConta(new ContaService.NovaConta(
                request.nomeCompleto(), request.email(), PAPEL, null));

        Supervisor supervisor = new Supervisor();
        supervisor.setUsuario(conta.usuario());
        supervisor.setEmpresa(empresa);
        supervisor.setCargo(opcional(request.cargo()));
        supervisor.getUsuario().setTelefone(com.insutec.gestao_estagios.shared.validacao.Telefone.normalizar(request.telefone()));
        supervisorRepository.save(supervisor);

        return ContaCriadaResponse.de(conta, PAPEL);
    }

    @Transactional(readOnly = true)
    public Page<SupervisorResponse> listar(Authentication autor, Pageable pageable) {
        return supervisorRepository.findByEmpresa_Id(empresaAtual.obter(autor).getId(), pageable)
                .map(this::resposta);
    }

    @Transactional
    public SupervisorResponse definirAtivo(Long id, boolean ativo, Authentication autor) {
        Supervisor supervisor = obterDaEmpresa(id, autor);
        supervisor.getUsuario().setContaAtiva(ativo);
        usuarioRepository.save(supervisor.getUsuario());
        return resposta(supervisor);
    }

    @Transactional
    public SenhaRepostaResponse reporSenha(Long id, Authentication autor) {
        Supervisor supervisor = obterDaEmpresa(id, autor);
        return new SenhaRepostaResponse(id, contaService.gerarNovaSenha(supervisor.getUsuario()));
    }

    /** Resumo para /api/me; null se o utilizador não for supervisor. */
    @Transactional(readOnly = true)
    public SupervisorResponse obterResumo(Long usuarioId) {
        return supervisorRepository.findById(usuarioId)
                .map(this::resposta)
                .orElse(null);
    }

    @Transactional
    public SupervisorResponse editar(Long id, com.insutec.gestao_estagios.supervisores.dto.EditarSupervisorRequest r,
                                     Authentication autor) {
        Supervisor supervisor = obterDaEmpresa(id, autor);
        supervisor.getUsuario().setNomeCompleto(r.nomeCompleto().trim());
        supervisor.getUsuario().setTelefone(com.insutec.gestao_estagios.shared.validacao.Telefone.normalizar(r.telefone()));
        supervisor.setCargo(com.insutec.gestao_estagios.shared.validacao.Texto.opcional(r.cargo()));
        supervisor.setDepartamento(com.insutec.gestao_estagios.shared.validacao.Texto.opcional(r.departamento()));
        supervisor.setFormacao(com.insutec.gestao_estagios.shared.validacao.Texto.opcional(r.formacao()));
        return resposta(supervisor);
    }

    private SupervisorResponse resposta(Supervisor s) {
        return SupervisorResponse.de(s).comEmailPendente(emailPendente.pendente(s.getId()).orElse(null));
    }

    private Supervisor obterDaEmpresa(Long id, Authentication autor) {
        Long empresaId = empresaAtual.obter(autor).getId();
        return supervisorRepository.findByIdAndEmpresa_Id(id, empresaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Supervisor não encontrado."));
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
