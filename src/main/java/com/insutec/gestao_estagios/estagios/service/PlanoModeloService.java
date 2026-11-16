package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.competencias.service.CompetenciaService;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.repository.CursoRepository;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloRequest;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloResponse;
import com.insutec.gestao_estagios.estagios.entity.PlanoModelo;
import com.insutec.gestao_estagios.estagios.entity.PlanoModeloAtividade;
import com.insutec.gestao_estagios.estagios.entity.PlanoModeloFase;
import com.insutec.gestao_estagios.estagios.repository.PlanoModeloRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.dto.PlanoBaseResumo;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.service.AlteracoesCriticasException;
import com.insutec.gestao_estagios.vagas.service.PlanoBaseVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Planos Base (modelos) da empresa — specs 2026-11-15 e 2026-11-16. Editar um modelo não toca nos estágios.
 * Um modelo pode gravar-se incompleto (etapa a etapa); se é mostrado numa vaga publicada, tem de ficar completo
 * e não se desativa.
 */
@Service
public class PlanoModeloService {

    static final String NAO_ENCONTRADO = "Modelo não encontrado.";
    static final String NOME_EM_USO = "Já existe um modelo ativo com este nome.";
    static final String EM_USO = "Este plano está a ser usado em vagas publicadas.";
    static final String FICARIA_INCOMPLETO = "O plano é mostrado em vagas publicadas e ficaria incompleto: ";

    private final PlanoModeloRepository repositorio;
    private final EmpresaAtual empresaAtual;
    private final CompetenciaService competencias;
    private final CursoRepository cursos;
    private final VagaRepository vagas;
    private final PlanoBaseVaga planoBase;
    private final UsuarioAtual usuarioAtual;
    private final Clock relogio;

    public PlanoModeloService(PlanoModeloRepository repositorio, EmpresaAtual empresaAtual,
                              CompetenciaService competencias, CursoRepository cursos, VagaRepository vagas,
                              PlanoBaseVaga planoBase, UsuarioAtual usuarioAtual, Clock relogio) {
        this.planoBase = planoBase;
        this.usuarioAtual = usuarioAtual;
        this.repositorio = repositorio;
        this.empresaAtual = empresaAtual;
        this.competencias = competencias;
        this.cursos = cursos;
        this.vagas = vagas;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public List<PlanoModeloResponse> listar(Boolean ativo, Authentication autor) {
        return repositorio.daEmpresa(empresaAtual.obter(autor).getId(), ativo).stream()
                .map(this::paraResponse).toList();
    }

    @Transactional(readOnly = true)
    public PlanoModeloResponse obter(Long id, Authentication autor) {
        return paraResponse(daEmpresa(id, autor));
    }

    @Transactional
    public PlanoModeloResponse criar(PlanoModeloRequest r, Authentication autor) {
        Empresa empresa = empresaAtual.obter(autor);
        exigirNomeLivre(empresa.getId(), r.nome(), null);
        PlanoModelo m = new PlanoModelo();
        m.setEmpresa(empresa);
        m.setAtivo(true);
        m.setCriadoEm(Instant.now(relogio));
        preencher(m, r);
        return paraResponse(repositorio.saveAndFlush(m));
    }

    @Transactional
    public PlanoModeloResponse atualizar(Long id, PlanoModeloRequest r, Authentication autor) {
        PlanoModelo m = daEmpresa(id, autor);
        if (m.isAtivo()) {
            exigirNomeLivre(m.getEmpresa().getId(), r.nome(), m.getId());
        }
        List<Vaga> publicadas = vagasPublicadasQueUsam(m.getId());
        PlanoBaseResumo antes = PlanoBaseVaga.resumoDe(m);
        preencher(m, r);
        boolean visivelMudou = !publicadas.isEmpty() && !antes.mesmoConteudo(PlanoBaseVaga.resumoDe(m));
        if (!publicadas.isEmpty()) {
            List<String> falta = ConsistenciaPlano.emFalta(m);
            if (!falta.isEmpty()) {
                throw new RegraNegocioException(FICARIA_INCOMPLETO + String.join(" ", falta));
            }
        }
        if (visivelMudou) {
            long ativos = planoBase.candidatosAtivos(publicadas);
            if (ativos > 0 && !Boolean.TRUE.equals(r.confirmarCriticas())) {
                throw new AlteracoesCriticasException(List.of("planoBase"), ativos);
            }
        }
        PlanoModelo gravado = repositorio.saveAndFlush(m);
        if (visivelMudou) {
            planoBase.modeloAlterado(gravado, publicadas, usuarioAtual.id(autor));
        }
        return paraResponse(gravado);
    }

    @Transactional
    public PlanoModeloResponse ativar(Long id, Authentication autor) {
        PlanoModelo m = daEmpresa(id, autor);
        if (!m.isAtivo()) {
            exigirNomeLivre(m.getEmpresa().getId(), m.getNome(), m.getId());
            m.setAtivo(true);
            m.setAtualizadoEm(Instant.now(relogio));
        }
        return paraResponse(m);
    }

    @Transactional
    public PlanoModeloResponse desativar(Long id, Authentication autor) {
        PlanoModelo m = daEmpresa(id, autor);
        if (m.isAtivo()) {
            if (!vagasPublicadasQueUsam(m.getId()).isEmpty()) {
                throw new RegraNegocioException(EM_USO);
            }
            m.setAtivo(false);
            m.setAtualizadoEm(Instant.now(relogio));
        }
        return paraResponse(m);
    }

    /** Para aplicar a um estágio: só os modelos ativos da própria empresa. */
    @Transactional(readOnly = true)
    public PlanoModelo modeloAtivoDaEmpresa(Long id, Authentication autor) {
        PlanoModelo m = daEmpresa(id, autor);
        if (!m.isAtivo()) {
            throw new RegraNegocioException("O modelo não está ativo.");
        }
        return m;
    }

    /** As vagas publicadas que mostram este Plano Base aos candidatos. */
    @Transactional(readOnly = true)
    public List<Vaga> vagasPublicadasQueUsam(Long modeloId) {
        return vagas.findByPlanoModelo_IdAndEstadoOrderByIdAsc(modeloId, EstadoVaga.PUBLICADA);
    }

    private PlanoModelo daEmpresa(Long id, Authentication autor) {
        return repositorio.findByIdAndEmpresa_Id(id, empresaAtual.obter(autor).getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException(NAO_ENCONTRADO));
    }

    private void exigirNomeLivre(Long empresaId, String nome, Long excluirId) {
        if (repositorio.nomeEmUso(empresaId, nome.trim(), excluirId)) {
            throw new RecursoDuplicadoException(NOME_EM_USO);
        }
    }

    private void preencher(PlanoModelo m, PlanoModeloRequest r) {
        m.setNome(r.nome().trim());
        m.setDescricao(vazioParaNull(r.descricao()));
        m.setDepartamento(vazioParaNull(r.departamento()));
        m.setRegime(vazioParaNull(r.regime()));
        m.setObjetivoGeral(vazioParaNull(r.objetivoGeral()));
        m.getObjetivosEspecificos().clear();
        lista(r.objetivosEspecificos()).forEach(o -> m.getObjetivosEspecificos().add(o.trim()));
        m.setCursos(cursos(r.cursoIds()));
        m.setCompetencias(competencias(r.competencias()));
        m.setAtualizadoEm(Instant.now(relogio));

        // Fases: substituídas pela lista; as atividades ligam-se pela chave escolhida pelo cliente.
        m.getAtividades().clear();
        m.getFases().clear();
        Map<String, PlanoModeloFase> porChave = new HashMap<>();
        int ordemFase = 1;
        for (PlanoModeloRequest.Fase f : lista(r.fases())) {
            PlanoModeloFase fase = new PlanoModeloFase();
            fase.setModelo(m);
            fase.setOrdem(ordemFase++);
            fase.setNome(f.nome().trim());
            fase.setFinalidade(vazioParaNull(f.finalidade()));
            m.getFases().add(fase);
            if (f.chave() != null && porChave.put(f.chave(), fase) != null) {
                throw new RegraNegocioException("A fase «" + f.nome().trim() + "» repete a chave de outra fase.");
            }
        }

        Set<String> codigos = new HashSet<>();
        int ordem = 1;
        for (PlanoModeloRequest.Item i : lista(r.atividades())) {
            if (i.diaInicio() != null && i.diaInicio() > i.diaPrazo()) {
                throw new RegraNegocioException("O dia de início não pode ser depois do prazo.");
            }
            PlanoModeloAtividade a = new PlanoModeloAtividade();
            a.setModelo(m);
            a.setOrdem(ordem);
            a.setTitulo(i.titulo().trim());
            a.setDescricao(vazioParaNull(i.descricao()));
            a.setDiaPrazo(i.diaPrazo());
            if (i.faseChave() != null) {
                PlanoModeloFase fase = porChave.get(i.faseChave());
                if (fase == null) {
                    throw new RegraNegocioException("A atividade «" + a.getTitulo() + "» indica uma fase que não existe.");
                }
                a.setFase(fase);
            }
            String codigo = vazioParaNull(i.codigo()) == null ? codigoPorOmissao(ordem) : i.codigo().trim();
            if (!codigos.add(codigo.toUpperCase())) {
                throw new RegraNegocioException("O código «" + codigo + "» repete-se no plano.");
            }
            a.setCodigo(codigo);
            a.setObjetivo(vazioParaNull(i.objetivo()));
            a.setCompetencias(competencias(i.competencias()));
            a.setOrientacoes(vazioParaNull(i.orientacoes()));
            a.setDiaInicio(i.diaInicio());
            a.setResponsavel(vazioParaNull(i.responsavel()));
            a.setResultadoEsperado(vazioParaNull(i.resultadoEsperado()));
            a.setCriterioConclusao(vazioParaNull(i.criterioConclusao()));
            a.setEvidencia(vazioParaNull(i.evidencia()));
            m.getAtividades().add(a);
            ordem++;
        }
    }

    /** A01, A02… pela ordem global das atividades. */
    static String codigoPorOmissao(int ordem) {
        return "A" + String.format("%02d", ordem);
    }

    private Set<Curso> cursos(List<Long> ids) {
        List<Long> pedidos = lista(ids);
        Set<Curso> encontrados = new LinkedHashSet<>(cursos.findAllById(new HashSet<>(pedidos)));
        if (encontrados.size() != new HashSet<>(pedidos).size()) {
            throw new RegraNegocioException("Curso não encontrado.");
        }
        return encontrados;
    }

    private Set<Competencia> competencias(List<String> nomes) {
        Set<Competencia> lista = new LinkedHashSet<>();
        lista(nomes).forEach(n -> lista.add(competencias.obterOuCriar(n.trim())));
        return lista;
    }

    private static <T> List<T> lista(List<T> l) {
        return l == null ? List.of() : l;
    }

    private static String vazioParaNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    PlanoModeloResponse paraResponse(PlanoModelo m) {
        return new PlanoModeloResponse(m.getId(), m.getNome(), m.getDescricao(), m.isAtivo(),
                m.getDepartamento(), m.getRegime(), m.getObjetivoGeral(), List.copyOf(m.getObjetivosEspecificos()),
                m.getCursos().stream().sorted(Comparator.comparing(Curso::getNome))
                        .map(c -> new PlanoModeloResponse.Curso(c.getId(), c.getNome())).toList(),
                nomes(m.getCompetencias()),
                m.getFases().stream().map(f -> new PlanoModeloResponse.Fase(f.getId(), f.getOrdem(), f.getNome(),
                        f.getFinalidade())).toList(),
                m.getAtividades().stream().map(a -> new PlanoModeloResponse.Item(
                        a.getId(), a.getOrdem(), a.getTitulo(), a.getDescricao(), a.getDiaPrazo(),
                        a.getFase() == null ? null : a.getFase().getId(), a.getCodigo(), a.getObjetivo(),
                        nomes(a.getCompetencias()), a.getOrientacoes(), a.getDiaInicio(), a.getResponsavel(),
                        a.getResultadoEsperado(), a.getCriterioConclusao(), a.getEvidencia())).toList(),
                ConsistenciaPlano.completo(m), ConsistenciaPlano.avisos(m),
                m.getId() == null ? List.of() : vagasPublicadasQueUsam(m.getId()).stream()
                        .map(v -> new PlanoModeloResponse.VagaRef(v.getId(), v.getTitulo())).toList(),
                m.getAtualizadoEm());
    }

    static List<String> nomes(Set<Competencia> lista) {
        return lista.stream().map(Competencia::getNome).toList();
    }
}
