package com.insutec.gestao_estagios.cartas.service;

import com.insutec.gestao_estagios.cartas.dto.CoordenadorCursoRequest;
import com.insutec.gestao_estagios.cartas.dto.CoordenadorCursoResponse;
import com.insutec.gestao_estagios.cartas.dto.EditarCoordenadorCursoRequest;
import com.insutec.gestao_estagios.cartas.entity.CoordenadorCurso;
import com.insutec.gestao_estagios.cartas.repository.CoordenadorCursoRepository;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.repository.CursoRepository;
import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.core.io.Resource;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Os coordenadores de curso (spec 2026-12-06): a Coordenação de Estágios cria as contas e escolhe os cursos; cada
 * coordenador carrega a sua assinatura. Um curso tem no máximo um coordenador ativo.
 */
@Service
public class CoordenadorCursoService {

    public static final String PAPEL = "COORDENADOR_CURSO";
    static final long LIMITE_IMAGEM = 1024 * 1024;

    private final CoordenadorCursoRepository repositorio;
    private final CursoRepository cursos;
    private final ContaService contaService;
    private final UsuarioAtual usuarioAtual;
    private final ArmazenamentoFicheiros armazenamento;

    public CoordenadorCursoService(CoordenadorCursoRepository repositorio, CursoRepository cursos, ContaService contaService,
                                   UsuarioAtual usuarioAtual, ArmazenamentoFicheiros armazenamento) {
        this.repositorio = repositorio;
        this.cursos = cursos;
        this.contaService = contaService;
        this.usuarioAtual = usuarioAtual;
        this.armazenamento = armazenamento;
    }

    @Transactional
    public ContaCriadaResponse criar(CoordenadorCursoRequest r, Authentication autor) {
        Instituicao instituicao = contaService.instituicaoDoAutor(autor);
        Set<Curso> escolhidos = cursosDaInstituicao(r.cursoIds(), instituicao.getId());
        exigirLivres(escolhidos, null);
        ContaService.ContaCriada conta = contaService.criarConta(new ContaService.NovaConta(r.nomeCompleto(), r.email(), PAPEL, instituicao));
        CoordenadorCurso c = new CoordenadorCurso();
        c.setUsuario(conta.usuario());
        c.setTitulo(opcional(r.titulo()));
        c.setCargo(r.cargo().trim());
        c.setCursos(escolhidos);
        repositorio.save(c);
        return ContaCriadaResponse.de(conta, PAPEL);
    }

    @Transactional(readOnly = true)
    public List<CoordenadorCursoResponse> listar(Authentication autor) {
        return repositorio.daInstituicao(contaService.instituicaoDoAutor(autor).getId()).stream().map(CoordenadorCursoResponse::de).toList();
    }

    @Transactional
    public CoordenadorCursoResponse editar(Long id, EditarCoordenadorCursoRequest r, Authentication autor) {
        CoordenadorCurso c = daInstituicao(id, autor);
        Set<Curso> escolhidos = cursosDaInstituicao(r.cursoIds(), c.getUsuario().getInstituicao().getId());
        if (Boolean.TRUE.equals(c.getUsuario().getContaAtiva())) {
            exigirLivres(escolhidos, c.getId());
        }
        c.setTitulo(opcional(r.titulo()));
        c.setCargo(r.cargo().trim());
        c.setCursos(escolhidos);
        return CoordenadorCursoResponse.de(c);
    }

    /** Ao reativar, os cursos não podem ter entretanto outro coordenador ativo. */
    @Transactional
    public CoordenadorCursoResponse definirAtivo(Long id, boolean ativo, Authentication autor) {
        CoordenadorCurso c = daInstituicao(id, autor);
        if (ativo) {
            exigirLivres(c.getCursos(), c.getId());
        }
        c.getUsuario().setContaAtiva(ativo);
        return CoordenadorCursoResponse.de(c);
    }

    /** O coordenador ativo do curso, se houver. */
    @Transactional(readOnly = true)
    public Optional<CoordenadorCurso> doCurso(long cursoId) {
        return repositorio.ativosDoCurso(cursoId).stream().findFirst();
    }

    /** Os cursos do coordenador autenticado (vazio para outro papel). */
    @Transactional(readOnly = true)
    public Set<Long> cursosDe(Authentication autor) {
        return repositorio.findById(usuarioAtual.id(autor))
                .map(c -> c.getCursos().stream().map(Curso::getId).collect(Collectors.toSet())).orElse(Set.of());
    }

    @Transactional(readOnly = true)
    public CoordenadorCursoResponse me(Authentication autor) {
        return CoordenadorCursoResponse.de(proprio(autor));
    }

    @Transactional
    public CoordenadorCursoResponse guardarAssinatura(MultipartFile ficheiro, Authentication autor) {
        CoordenadorCurso c = proprio(autor);
        Ficheiro antiga = c.getAssinatura();
        c.setAssinatura(armazenamento.guardarPng(ficheiro, "assinaturas", c.getUsuario(), LIMITE_IMAGEM,
                "A assinatura tem de ser uma imagem PNG."));
        if (antiga != null) {
            armazenamento.apagar(antiga);
        }
        return CoordenadorCursoResponse.de(c);
    }

    @Transactional(readOnly = true)
    public Resource assinatura(Authentication autor) {
        CoordenadorCurso c = proprio(autor);
        if (c.getAssinatura() == null) {
            throw new RecursoNaoEncontradoException("Ainda não carregou a sua assinatura.");
        }
        return armazenamento.ler(c.getAssinatura());
    }

    private CoordenadorCurso proprio(Authentication autor) {
        return repositorio.findById(usuarioAtual.id(autor))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Coordenador de curso não encontrado."));
    }

    private CoordenadorCurso daInstituicao(Long id, Authentication autor) {
        return repositorio.findByIdAndUsuario_Instituicao_Id(id, contaService.instituicaoDoAutor(autor).getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Coordenador de curso não encontrado."));
    }

    private Set<Curso> cursosDaInstituicao(List<Long> ids, Long instituicaoId) {
        Set<Curso> escolhidos = new HashSet<>();
        for (Long id : new HashSet<>(ids)) {
            Curso k = cursos.findById(id).filter(x -> x.getInstituicao().getId().equals(instituicaoId))
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Curso não encontrado."));
            escolhidos.add(k);
        }
        return escolhidos;
    }

    /** Nenhum destes cursos pode ter outro coordenador ativo (o próprio, {@code proprioId}, não conta). */
    private void exigirLivres(Set<Curso> escolhidos, Long proprioId) {
        escolhidos.stream().sorted(java.util.Comparator.comparing(Curso::getNome)).forEach(k -> {
            boolean ocupado = repositorio.ativosDoCurso(k.getId()).stream().anyMatch(c -> !c.getId().equals(proprioId));
            if (ocupado) {
                throw new RecursoDuplicadoException("O curso " + k.getNome() + " já tem coordenador.");
            }
        });
    }

    private static String opcional(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
