package com.insutec.gestao_estagios.cursos.service;

import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.cursos.dto.CursoRequest;
import com.insutec.gestao_estagios.cursos.dto.CursoResponse;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.repository.CursoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import java.util.List;

@Service
public class CursoService {

    private final CursoRepository cursoRepository;
    private final ContaService contaService;
    private final MarcadorVetores marcador;

    public CursoService(CursoRepository cursoRepository, ContaService contaService, MarcadorVetores marcador) {
        this.cursoRepository = cursoRepository;
        this.contaService = contaService;
        this.marcador = marcador;
    }

    @Transactional
    public CursoResponse criar(CursoRequest request, Authentication autor) {
        Instituicao instituicao = contaService.instituicaoDoAutor(autor);
        String nome = request.nome().trim();

        if (cursoRepository.existsByInstituicao_IdAndNomeIgnoreCase(instituicao.getId(), nome)) {
            throw new RecursoDuplicadoException("Já existe um curso com este nome.");
        }

        Curso curso = new Curso();
        curso.setInstituicao(instituicao);
        preencher(curso, request);
        Curso guardado = cursoRepository.save(curso);
        marcador.curso(guardado.getId());
        return CursoResponse.de(guardado);
    }

    @Transactional
    public CursoResponse atualizar(Long id, CursoRequest request, Authentication autor) {
        Curso curso = obterDaInstituicao(id, autor);
        String nome = request.nome().trim();

        if (cursoRepository.existsByInstituicao_IdAndNomeIgnoreCaseAndIdNot(
                curso.getInstituicao().getId(), nome, id)) {
            throw new RecursoDuplicadoException("Já existe um curso com este nome.");
        }

        preencher(curso, request);
        Curso guardado = cursoRepository.save(curso);
        marcador.curso(guardado.getId());
        return CursoResponse.de(guardado);
    }

    @Transactional
    public CursoResponse definirAtivo(Long id, boolean ativo, Authentication autor) {
        Curso curso = obterDaInstituicao(id, autor);
        curso.setAtivo(ativo);
        return CursoResponse.de(cursoRepository.save(curso));
    }

    @Transactional(readOnly = true)
    /** todos = também os inativos (só a coordenação e o ADMIN, para os poderem reativar). */
    public List<CursoResponse> listar(Authentication autor, boolean todos) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        boolean gestao = UsuarioAtual.temPapel(autor, "INSTITUICAO") || UsuarioAtual.temPapel(autor, "ADMIN");
        List<Curso> cursos = todos && gestao
                ? cursoRepository.findByInstituicao_IdOrderByNome(instituicaoId)
                : cursoRepository.findByInstituicao_IdAndAtivoTrueOrderByNome(instituicaoId);
        return cursos.stream().map(CursoResponse::de).toList();
    }

    /** Curso ativo da instituição indicada, para associar a um estudante. */
    @Transactional(readOnly = true)
    public Curso obterAtivo(Long cursoId, Long instituicaoId) {
        return cursoRepository.findById(cursoId)
                .filter(c -> Boolean.TRUE.equals(c.getAtivo()))
                .filter(c -> c.getInstituicao().getId().equals(instituicaoId))
                .orElseThrow(() -> new RegraNegocioException(
                        "O curso indicado não existe ou está inativo."));
    }

    private Curso obterDaInstituicao(Long id, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        return cursoRepository.findById(id)
                .filter(c -> c.getInstituicao().getId().equals(instituicaoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Curso não encontrado."));
    }

    /** Sigla omitida (null) mantém a atual; sigla vazia retira-a. */
    private static void preencher(Curso curso, CursoRequest request) {
        curso.setNome(request.nome().trim());
        if (request.sigla() != null) {
            curso.setSigla(request.sigla().isBlank() ? null : request.sigla().trim());
        }
    }
}
