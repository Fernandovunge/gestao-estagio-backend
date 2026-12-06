package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;

import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Obtém o estágio verificando quem pede (spec da Fase 4, §9). Fora do
 * alcance responde 404, para não revelar que o estágio existe. As variantes
 * de escrita bloqueiam a linha.
 */
@Component
public class AcessoEstagio {

    private final EstagioRepository estagioRepository;
    private final UsuarioAtual usuarioAtual;
    private final EmpresaAtual empresaAtual;
    private final ContaService contaService;

    /** Nulo só nos testes que constroem o acesso à mão (sem a leitura pelo coordenador de curso). */
    private final com.insutec.gestao_estagios.cartas.repository.CoordenadorCursoRepository coordenadoresCurso;

    @org.springframework.beans.factory.annotation.Autowired
    public AcessoEstagio(EstagioRepository estagioRepository, UsuarioAtual usuarioAtual, EmpresaAtual empresaAtual,
                         ContaService contaService,
                         com.insutec.gestao_estagios.cartas.repository.CoordenadorCursoRepository coordenadoresCurso) {
        this.estagioRepository = estagioRepository;
        this.usuarioAtual = usuarioAtual;
        this.empresaAtual = empresaAtual;
        this.contaService = contaService;
        this.coordenadoresCurso = coordenadoresCurso;
    }

    public AcessoEstagio(EstagioRepository estagioRepository, UsuarioAtual usuarioAtual,
                         EmpresaAtual empresaAtual, ContaService contaService) {
        this(estagioRepository, usuarioAtual, empresaAtual, contaService, null);
    }

    /** Qualquer perfil envolvido no estágio, a coordenação da instituição ou o ADMIN. */
    public Estagio paraLeitura(Long id, Authentication autor) {
        return obter(id, estagioRepository::findById, e -> podeLer(e, autor));
    }

    /**
     * O estagiário só vê o plano e as atividades depois de o plano estar formalizado, isto é, depois de o estágio
     * começar (spec 2026-11-20). Na preparação, o plano é interno da empresa.
     */
    public boolean planoOcultoAoEstudante(Estagio e, Authentication autor) {
        return antesDoInicio(e) && ehEstudante(e, autor);
    }

    /**
     * O estágio nunca chegou a começar, por isso o plano não foi formalizado: ainda em preparação, ou interrompido
     * na preparação (o início efetivo só se grava quando o estágio começa, ao mesmo tempo que a formalização).
     */
    public static boolean antesDoInicio(Estagio e) {
        return e.getEstado() == EstadoEstagio.EM_PREPARACAO
                || (e.getEstado() == EstadoEstagio.INTERROMPIDO && e.getInicioEfetivo() == null);
    }

    public Estagio doEstudante(Long id, Authentication autor) {
        return paraEscrita(id, e -> ehEstudante(e, autor));
    }

    public Estagio daEmpresa(Long id, Authentication autor) {
        return paraEscrita(id, e -> ehEmpresa(e, autor));
    }

    /** Quem acompanha no local: o supervisor; num estágio externo, o orientador (spec 2026-11-01). */
    public Estagio doAcompanhante(Long id, Authentication autor) {
        return paraEscrita(id, e -> ehAcompanhante(e, autor));
    }

    public Estagio doOrientador(Long id, Authentication autor) {
        return paraEscrita(id, e -> ehOrientador(e, autor));
    }

    public Estagio daCoordenacao(Long id, Authentication autor) {
        return paraEscrita(id, e -> ehCoordenacao(e, autor));
    }

    /** Empresa ou supervisor atual do estágio, ou o orientador de um externo (ex.: mudar o horário). */
    public Estagio daEmpresaOuSupervisor(Long id, Authentication autor) {
        return paraEscrita(id, e -> ehEmpresa(e, autor) || ehAcompanhante(e, autor));
    }

    /** Quem escreve o plano de atividades: a empresa; num estágio externo ou interno, o orientador (spec 2026-11-15, 2026-11-23). */
    public Estagio doAutorDoPlano(Long id, Authentication autor) {
        return paraEscrita(id, e -> ehEmpresa(e, autor) || (e.isOrientadorAcompanha() && ehOrientador(e, autor)));
    }

    /** Quem pode mexer no plano de um estágio: empresa, supervisor atual, ou orientador num externo ou interno (spec 2026-11-16). */
    public Estagio doEditorDoPlano(Long id, Authentication autor) {
        return paraEscrita(id, e -> papelNoPlano(e, autor) != null);
    }

    /** O papel de quem mexe no plano, ou null se não pode. */
    public PapelPlano papelNoPlano(Estagio e, Authentication autor) {
        if (ehEmpresa(e, autor)) {
            return PapelPlano.EMPRESA;
        }
        if (e.isOrientadorAcompanha() && ehOrientador(e, autor)) {
            return PapelPlano.ORIENTADOR_EXTERNO;
        }
        return ehSupervisor(e, autor) ? PapelPlano.SUPERVISOR : null;
    }

    /** Papéis no plano de atividades: a empresa (ou o orientador num externo) define-o; o supervisor detalha-o. */
    public enum PapelPlano { EMPRESA, SUPERVISOR, ORIENTADOR_EXTERNO }

    /** Estudante ou empresa do estágio (ex.: pedido de interrupção). */
    public Estagio doEstudanteOuEmpresa(Long id, Authentication autor) {
        return paraEscrita(id, e -> ehEstudante(e, autor) || ehEmpresa(e, autor));
    }

    /** Usado também por quem decide entre estudante e supervisor (ex.: concluir uma tarefa). */
    public boolean ehEstudante(Estagio e, Authentication autor) {
        return UsuarioAtual.temPapel(autor, "ESTUDANTE")
                && e.getEstudante().getId().equals(usuarioAtual.id(autor));
    }

    public boolean ehSupervisor(Estagio e, Authentication autor) {
        return UsuarioAtual.temPapel(autor, "SUPERVISOR") && e.getSupervisor() != null
                && e.getSupervisor().getId().equals(usuarioAtual.id(autor));
    }

    /** Supervisor do estágio; num estágio externo ou interno (sem supervisor), o orientador faz esse papel. */
    public boolean ehAcompanhante(Estagio e, Authentication autor) {
        return ehSupervisor(e, autor) || (e.isOrientadorAcompanha() && ehOrientador(e, autor));
    }

    private boolean ehEmpresa(Estagio e, Authentication autor) {
        // Num estágio externo ou interno a empresa não tem papel no sistema, mesmo que o NIF seja de uma parceira.
        return !e.isOrientadorAcompanha() && UsuarioAtual.temPapel(autor, "EMPRESA")
                && e.getEmpresa().getId().equals(empresaAtual.obter(autor).getId());
    }

    private boolean ehOrientador(Estagio e, Authentication autor) {
        return UsuarioAtual.temPapel(autor, "ORIENTADOR") && e.getOrientador() != null
                && e.getOrientador().getId().equals(usuarioAtual.id(autor));
    }

    public boolean ehCoordenacao(Estagio e, Authentication autor) {
        if (!UsuarioAtual.temPapel(autor, "INSTITUICAO") || e.getEstudante().getInstituicao() == null) {
            return false;
        }
        return Objects.equals(e.getEstudante().getInstituicao().getId(),
                contaService.instituicaoDoAutor(autor).getId());
    }

    private boolean podeLer(Estagio e, Authentication autor) {
        return UsuarioAtual.temPapel(autor, "ADMIN")
                || ehEstudante(e, autor) || ehEmpresa(e, autor) || ehSupervisor(e, autor)
                || ehOrientador(e, autor) || ehCoordenacao(e, autor) || ehCoordenadorDoCurso(e, autor);
    }

    /** Só leitura (spec 2026-12-06): o coordenador de curso ativo vê os estágios dos estudantes dos seus cursos. */
    public boolean ehCoordenadorDoCurso(Estagio e, Authentication autor) {
        return coordenadoresCurso != null && UsuarioAtual.temPapel(autor, "COORDENADOR_CURSO") && e.getEstudante().getCurso() != null
                && coordenadoresCurso.coordena(usuarioAtual.id(autor), e.getEstudante().getCurso().getId());
    }

    private Estagio paraEscrita(Long id, Predicate<Estagio> permitido) {
        return obter(id, estagioRepository::findByIdParaAtualizar, permitido);
    }

    private static Estagio obter(Long id, Function<Long, Optional<Estagio>> leitura, Predicate<Estagio> permitido) {
        return leitura.apply(id)
                .filter(permitido)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estágio não encontrado."));
    }
}
