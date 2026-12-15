package com.insutec.gestao_estagios.vagas.service;

import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.ia.compatibilidade.ServicoCompatibilidade;
import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.dto.EditarVagaRequest;
import com.insutec.gestao_estagios.vagas.dto.VagaAlteracaoResponse;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.entity.VagaAlteracao;
import com.insutec.gestao_estagios.vagas.eventos.VagaAlterada;
import com.insutec.gestao_estagios.vagas.repository.VagaAlteracaoRepository;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Editar uma vaga da empresa (Fase 4 C). Em rascunho tudo é livre; numa vaga publicada as alterações
 * simples gravam-se logo e as críticas pedem confirmação quando há candidaturas ativas. As alterações
 * de uma vaga publicada ficam no histórico.
 */
@Service
public class EdicaoVagaService {

    static final List<EstadoCandidatura> ATIVAS =
            List.of(EstadoCandidatura.SUBMETIDA, EstadoCandidatura.EM_ENTREVISTA, EstadoCandidatura.APROVADA);
    static final List<EstadoCandidatura> OCUPAM_LUGAR = List.of(EstadoCandidatura.APROVADA, EstadoCandidatura.CONFIRMADA);
    /** Mudam o perfil do candidato ideal: com candidaturas ativas, pedem confirmação e avisam os candidatos. */
    static final Set<String> CRITICOS = Set.of("titulo", "requisitos", "areaFormacao", "modalidade", "competencias", "cursosAlvo",
            "soCursosIndicados", "anoMinimo", "modalidadeExigida");
    /** Os requisitos obrigatórios (elegibilidade): mudam quem pode ficar com a vaga, sem mexer no vetor. */
    private static final Set<String> OBRIGATORIOS = Set.of("soCursosIndicados", "anoMinimo", "modalidadeExigida");
    /** Os campos que entram na compatibilidade (o vetor da vaga é recalculado). */
    private static final Set<String> DO_TEXTO = Set.of("titulo", "descricao", "requisitos", "areaFormacao", "modalidade", "localizacao");
    private static final Set<String> MODALIDADES = Set.of("PRESENCIAL", "REMOTO", "HIBRIDO");

    private final VagaRepository vagas;
    private final EmpresaAtual empresaAtual;
    private final CandidaturaRepository candidaturas;
    private final VagaAlteracaoRepository alteracoes;
    private final UsuarioRepository usuarios;
    private final UsuarioAtual usuarioAtual;
    private final VagaService respostas;
    private final RequisitosVaga requisitos;
    private final MarcadorVetores marcador;
    private final ServicoCompatibilidade compatibilidade;
    private final ApplicationEventPublisher eventos;

    public EdicaoVagaService(VagaRepository vagas, EmpresaAtual empresaAtual, CandidaturaRepository candidaturas,
                             VagaAlteracaoRepository alteracoes, UsuarioRepository usuarios, UsuarioAtual usuarioAtual,
                             VagaService respostas, RequisitosVaga requisitos, MarcadorVetores marcador,
                             ServicoCompatibilidade compatibilidade, ApplicationEventPublisher eventos) {
        this.compatibilidade = compatibilidade;
        this.requisitos = requisitos;
        this.vagas = vagas;
        this.empresaAtual = empresaAtual;
        this.candidaturas = candidaturas;
        this.alteracoes = alteracoes;
        this.usuarios = usuarios;
        this.usuarioAtual = usuarioAtual;
        this.respostas = respostas;
        this.marcador = marcador;
        this.eventos = eventos;
    }

    /** A vaga da própria empresa, em qualquer estado. */
    @Transactional(readOnly = true)
    public VagaResponse obterMinha(Long id, Authentication autor) {
        return respostas.paraResposta(vagaDaEmpresa(id, autor, false));
    }

    @Transactional
    public VagaResponse editar(Long id, EditarVagaRequest p, Authentication autor) {
        Vaga v = vagaDaEmpresa(id, autor, true);
        if (v.getEstado() != EstadoVaga.RASCUNHO && v.getEstado() != EstadoVaga.PUBLICADA) {
            throw new RegraNegocioException("Não é possível alterar uma vaga encerrada.");
        }
        String modalidade = p.modalidade().trim().toUpperCase(Locale.ROOT);
        if (!MODALIDADES.contains(modalidade)) {
            throw new RegraNegocioException("Modalidade inválida. Utilize PRESENCIAL, REMOTO ou HIBRIDO.");
        }
        Valores novos = new Valores(p.titulo().trim(), p.descricao().trim(), opcional(p.requisitos()), p.areaFormacao().trim(),
                modalidade, opcional(p.localizacao()), p.numeroVagas(), p.dataLimiteCandidatura(),
                Boolean.TRUE.equals(p.soCursosIndicados()), p.anoMinimo(), Boolean.TRUE.equals(p.modalidadeExigida()));

        // As listas validam-se antes de tudo: um erro do catálogo dá 422 sem pedir confirmação.
        var catalogo = p.competencias() == null ? null : requisitos.validarCompetencias(p.competencias());
        var cursosPedidos = p.cursoIds() == null ? null : requisitos.validarCursos(p.cursoIds());

        if (v.getEstado() == EstadoVaga.RASCUNHO) {
            if (novos.limite().isBefore(LocalDate.now())) {
                throw new RegraNegocioException("A data-limite de candidatura não pode estar no passado.");
            }
            aplicar(v, novos);
            aplicarListas(v, p, catalogo, cursosPedidos);
            marcador.vaga(v.getId());
            return respostas.paraResposta(v);
        }

        if (novos.limite().isBefore(v.getDataLimiteCandidatura())) {
            throw new RegraNegocioException("A data-limite só pode ser adiada.");
        }
        long ocupados = candidaturas.countByVaga_IdAndEstadoIn(v.getId(), OCUPAM_LUGAR);
        if (novos.lugares() < ocupados) {
            throw new RegraNegocioException("Não pode ter menos lugares do que ofertas e confirmações (" + ocupados + ").");
        }
        List<Mudanca> mudancas = mudancas(v, novos);
        List<String> resumo = new ArrayList<>(mudancas.stream().filter(m -> CRITICOS.contains(m.campo())).map(EdicaoVagaService::resumo).toList());
        List<String> criticos = new ArrayList<>(mudancas.stream().map(Mudanca::campo).filter(CRITICOS::contains).toList());
        if (catalogo != null && RequisitosVaga.obrigatoriasMudam(v, p.competencias())) {
            criticos.add("competencias");
            resumo.add("competências obrigatórias");
        }
        if (cursosPedidos != null && RequisitosVaga.cursosMudam(v, p.cursoIds())) {
            criticos.add("cursosAlvo");
            resumo.add("cursos-alvo");
        }
        long ativos = exigirConfirmacao(v.getId(), criticos, p.confirmarCriticas());
        String competenciasAntes = RequisitosVaga.competenciasLegiveis(v);
        String cursosAntes = RequisitosVaga.nomesCursos(v);
        aplicar(v, novos);
        aplicarListas(v, p, catalogo, cursosPedidos);
        comparar(mudancas, "competencias", competenciasAntes, RequisitosVaga.competenciasLegiveis(v));
        comparar(mudancas, "cursosAlvo", cursosAntes, RequisitosVaga.nomesCursos(v));
        Long autorId = usuarioAtual.id(autor);
        registarAlteracoes(v, autorId, mudancas);
        if (ativos > 0) {
            eventos.publishEvent(new VagaAlterada(v.getId(), resumo, autorId));
        }
        if (mudancas.stream().anyMatch(m -> DO_TEXTO.contains(m.campo()) || m.campo().equals("competencias") || m.campo().equals("cursosAlvo"))) {
            marcador.vaga(v.getId());
        }
        if (mudancas.stream().anyMatch(m -> OBRIGATORIOS.contains(m.campo()) || m.campo().equals("cursosAlvo"))) {
            compatibilidade.atualizarCandidaturasDaVaga(v.getId());
        }
        return respostas.paraResposta(v);
    }

    @Transactional(readOnly = true)
    public List<VagaAlteracaoResponse> alteracoes(Long id, Authentication autor) {
        Vaga v = vagaDaEmpresa(id, autor, false);
        return alteracoes.findByVaga_IdOrderByAlteradoEmDescIdDesc(v.getId()).stream()
                .map(a -> new VagaAlteracaoResponse(a.getCampo(), a.getAntes(), a.getDepois(), Ref.de(a.getAlteradoPor()), a.getAlteradoEm()))
                .toList();
    }

    /** Críticas numa vaga com candidaturas ativas: sem confirmação, 409 (nada é gravado). Devolve os ativos. */
    long exigirConfirmacao(Long vagaId, List<String> criticos, Boolean confirmar) {
        if (criticos.isEmpty()) {
            return 0;
        }
        long ativos = candidatosAtivos(vagaId);
        if (ativos > 0 && !Boolean.TRUE.equals(confirmar)) {
            throw new AlteracoesCriticasException(criticos, ativos);
        }
        return ativos;
    }

    /** Guarda uma linha por campo alterado (só se chama para vagas publicadas). */
    public void registarAlteracoes(Vaga v, Long autorId, List<Mudanca> mudancas) {
        if (mudancas.isEmpty()) {
            return;
        }
        Usuario autor = usuarios.getReferenceById(autorId);
        Instant agora = Instant.now();
        alteracoes.saveAll(mudancas.stream()
                .map(m -> new VagaAlteracao(v, autor, agora, m.campo(), m.antes(), m.depois()))
                .toList());
    }

    public long candidatosAtivos(Long vagaId) {
        return candidaturas.countByVaga_IdAndEstadoIn(vagaId, ATIVAS);
    }

    /** A vaga da empresa autenticada; de outra empresa (ou inexistente) é 404. */
    Vaga vagaDaEmpresa(Long id, Authentication autor, boolean bloquear) {
        Long empresaId = empresaAtual.obter(autor).getId();
        return (bloquear ? vagas.findByIdParaAtualizar(id) : vagas.findById(id))
                .filter(v -> v.getEmpresa().getId().equals(empresaId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Vaga não encontrada."));
    }

    private record Valores(String titulo, String descricao, String requisitos, String area, String modalidade,
                           String localizacao, int lugares, LocalDate limite, boolean soCursos, Short anoMinimo,
                           boolean modalidadeExigida) {
    }

    /** Pela ordem fixa dos campos (os críticos saem pela ordem titulo, requisitos, areaFormacao, modalidade). */
    private static List<Mudanca> mudancas(Vaga v, Valores n) {
        List<Mudanca> m = new ArrayList<>();
        comparar(m, "titulo", v.getTitulo(), n.titulo());
        comparar(m, "descricao", v.getDescricao(), n.descricao());
        comparar(m, "requisitos", v.getRequisitos(), n.requisitos());
        comparar(m, "areaFormacao", v.getAreaFormacao(), n.area());
        comparar(m, "modalidade", v.getModalidade(), n.modalidade());
        comparar(m, "localizacao", v.getLocalizacao(), n.localizacao());
        comparar(m, "numeroVagas", String.valueOf(v.getNumeroVagas()), String.valueOf(n.lugares()));
        comparar(m, "dataLimiteCandidatura", String.valueOf(v.getDataLimiteCandidatura()), String.valueOf(n.limite()));
        comparar(m, "soCursosIndicados", simNao(v.isSoCursosIndicados()), simNao(n.soCursos()));
        comparar(m, "anoMinimo", ano(v.getAnoMinimo()), ano(n.anoMinimo()));
        comparar(m, "modalidadeExigida", simNao(v.isModalidadeExigida()), simNao(n.modalidadeExigida()));
        return m;
    }

    private static void comparar(List<Mudanca> m, String campo, String antes, String depois) {
        if (!Objects.equals(antes, depois)) {
            m.add(new Mudanca(campo, antes, depois));
        }
    }

    private void aplicarListas(Vaga v, EditarVagaRequest p, java.util.Map<Long, Competencia> catalogo,
                               java.util.Map<Long, Curso> cursosPedidos) {
        if (catalogo != null) {
            requisitos.aplicarCompetencias(v, p.competencias(), catalogo);
        }
        if (cursosPedidos != null) {
            requisitos.aplicarCursos(v, cursosPedidos);
        }
    }

    private static void aplicar(Vaga v, Valores n) {
        v.setTitulo(n.titulo());
        v.setDescricao(n.descricao());
        v.setRequisitos(n.requisitos());
        v.setAreaFormacao(n.area());
        v.setModalidade(n.modalidade());
        v.setLocalizacao(n.localizacao());
        v.setNumeroVagas(n.lugares());
        v.setDataLimiteCandidatura(n.limite());
        v.setSoCursosIndicados(n.soCursos());
        v.setAnoMinimo(n.anoMinimo());
        v.setModalidadeExigida(n.modalidadeExigida());
    }

    private static String simNao(boolean valor) {
        return valor ? "Sim" : "Não";
    }

    private static String ano(Short ano) {
        return ano == null ? "Qualquer ano" : ano + ".º ano";
    }

    private static final java.util.Map<String, String> NOME_CAMPO = java.util.Map.of(
            "titulo", "título", "requisitos", "requisitos", "areaFormacao", "área de formação", "modalidade", "modalidade",
            "soCursosIndicados", "só os cursos indicados", "anoMinimo", "ano mínimo",
            "modalidadeExigida", "modalidade obrigatória");
    private static final java.util.Map<String, String> NOME_MODALIDADE = java.util.Map.of(
            "PRESENCIAL", "Presencial", "REMOTO", "Remoto", "HIBRIDO", "Híbrido");

    /** "modalidade (Remoto → Presencial)" nos campos curtos; só o nome nos outros. */
    static String resumo(Mudanca m) {
        String nome = NOME_CAMPO.getOrDefault(m.campo(), m.campo());
        return switch (m.campo()) {
            case "modalidade" -> nome + " (" + NOME_MODALIDADE.getOrDefault(m.antes(), m.antes()) + " → "
                    + NOME_MODALIDADE.getOrDefault(m.depois(), m.depois()) + ")";
            case "areaFormacao", "anoMinimo", "soCursosIndicados", "modalidadeExigida" ->
                    nome + " (" + m.antes() + " → " + m.depois() + ")";
            default -> nome;
        };
    }

    private static String opcional(String t) {
        return t == null || t.isBlank() ? null : t.trim();
    }
}
