package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.repository.FichaEmpresaRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.avaliacao.service.FichaDaEmpresa;
import com.insutec.gestao_estagios.avaliacao.service.Prazos;
import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoResponse;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.estagios.dto.ResumoResponse;
import com.insutec.gestao_estagios.estagios.entity.DiaEspecial;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoPedido;
import com.insutec.gestao_estagios.estagios.entity.PedidoInterrupcao;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.repository.PedidoInterrupcaoRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Os estágios do orientador, do supervisor ou da empresa com o progresso e o que está pendente (painel).
 * Carrega os dados de todos os estágios com uma consulta por tabela e reutiliza o cálculo do resumo.
 */
@Service
public class AcompanhamentoService {

    /** Em risco: horas validadas abaixo desta fração do esperado, ou assiduidade abaixo do limite. */
    static final BigDecimal FRACAO_HORAS = new BigDecimal("0.8");
    static final double ASSIDUIDADE_MINIMA = 85.0;
    /** Atividades não entregues + rejeitadas a partir das quais o estágio fica em risco. */
    static final int ATIVIDADES_EM_FALTA = 2;

    private final EstagioRepository estagios;
    private final RegistoDiarioRepository registos;
    private final DiaEspecialRepository dias;
    private final AtividadeRepository atividades;
    private final AvaliacaoRepository avaliacoes;
    private final RelatorioEstagioRepository relatorios;
    private final FichaEmpresaRepository fichas;
    private final PedidoInterrupcaoRepository pedidos;
    private final UsuarioAtual usuarioAtual;
    private final EmpresaAtual empresaAtual;
    private final EstagiosProperties propriedades;
    private final AvaliacaoProperties propriedadesAvaliacao;
    private final Clock relogio;

    public AcompanhamentoService(EstagioRepository estagios, RegistoDiarioRepository registos, DiaEspecialRepository dias,
                                 AtividadeRepository atividades, AvaliacaoRepository avaliacoes,
                                 RelatorioEstagioRepository relatorios, FichaEmpresaRepository fichas,
                                 PedidoInterrupcaoRepository pedidos, UsuarioAtual usuarioAtual,
                                 EmpresaAtual empresaAtual, EstagiosProperties propriedades,
                                 AvaliacaoProperties propriedadesAvaliacao, Clock relogio) {
        this.estagios = estagios;
        this.registos = registos;
        this.dias = dias;
        this.atividades = atividades;
        this.avaliacoes = avaliacoes;
        this.relatorios = relatorios;
        this.fichas = fichas;
        this.pedidos = pedidos;
        this.usuarioAtual = usuarioAtual;
        this.empresaAtual = empresaAtual;
        this.propriedades = propriedades;
        this.propriedadesAvaliacao = propriedadesAvaliacao;
        this.relogio = relogio;
    }

    /**
     * todos = false: em preparação, em curso e concluídos com a avaliação por fechar
     * (para o supervisor, também com a ficha por submeter). Para a empresa: em preparação e em curso.
     */
    @Transactional(readOnly = true)
    public List<AcompanhamentoResponse> listar(boolean todos, Authentication autor) {
        boolean empresa = UsuarioAtual.temPapel(autor, "EMPRESA");
        boolean supervisor = !empresa && UsuarioAtual.temPapel(autor, "SUPERVISOR");
        List<Estagio> lista;
        if (empresa) {
            lista = estagios.findByEmpresa_IdAndExternoFalseOrderByDataInicio(empresaAtual.obter(autor).getId());
        } else if (supervisor) {
            lista = estagios.findBySupervisor_IdOrderByDataInicio(usuarioAtual.id(autor));
        } else {
            lista = estagios.findByOrientador_IdOrderByDataInicio(usuarioAtual.id(autor));
        }
        return montar(lista, todos, empresa, supervisor);
    }

    /** Os estágios da empresa (todos os estados, sem os externos), como a empresa os vê: para os relatórios. */
    @Transactional(readOnly = true)
    public List<AcompanhamentoResponse> daEmpresa(Long empresaId) {
        return montar(estagios.findByEmpresa_IdAndExternoFalseOrderByDataInicio(empresaId), true, true, false);
    }

    /** Estes estágios (todos os estados), como o orientador os vê: para os relatórios da coordenação. */
    @Transactional(readOnly = true)
    public List<AcompanhamentoResponse> dosEstagios(List<Long> ids) {
        return ids.isEmpty() ? List.of() : montar(estagios.findAllById(ids), true, false, false);
    }

    private List<AcompanhamentoResponse> montar(List<Estagio> lista, boolean todos, boolean empresa, boolean supervisor) {
        if (lista.isEmpty()) {
            return List.of();
        }
        List<Long> ids = lista.stream().map(Estagio::getId).toList();
        Map<Long, List<RegistoDiario>> registosPor = agrupar(registos.findByEstagio_IdIn(ids), r -> r.getEstagio().getId());
        Map<Long, List<DiaEspecial>> diasPor = agrupar(dias.findByEstagio_IdIn(ids), d -> d.getEstagio().getId());
        Map<Long, List<Atividade>> atividadesPor = agrupar(atividades.findByEstagio_IdIn(ids), t -> t.getEstagio().getId());
        Map<Long, Avaliacao> avaliacaoPor = avaliacoes.findByEstagio_IdIn(ids).stream()
                .collect(Collectors.toMap(a -> a.getEstagio().getId(), a -> a, (a, b) -> a));
        List<RelatorioEstagio> finais = avaliacaoPor.isEmpty() ? List.of()
                : relatorios.findByAvaliacao_IdInAndTipo(avaliacaoPor.values().stream().map(Avaliacao::getId).toList(),
                        TipoRelatorio.FINAL);
        Set<Long> avaliacoesComRelatorio = finais.stream().map(r -> r.getAvaliacao().getId()).collect(Collectors.toSet());
        // Estágio sem acompanhamento: o orientador devolveu o relatório e espera a nova versão.
        Set<Long> relatorioDevolvido = finais.stream().filter(r -> r.getDevolvidoEm() != null)
                .map(r -> r.getAvaliacao().getId()).collect(Collectors.toSet());
        Map<Long, Boolean> fichaSubmetidaPor = avaliacaoPor.isEmpty() ? Map.of()
                : fichas.findByAvaliacao_IdIn(avaliacaoPor.values().stream().map(Avaliacao::getId).toList()).stream()
                        .collect(Collectors.toMap(f -> f.getAvaliacao().getId(), f -> f.getSubmetidaEm() != null, (a, b) -> a));
        Map<Long, Instant> interrupcaoPor = pedidos.findByEstagio_IdInAndEstado(ids, EstadoPedido.ABERTO).stream()
                .collect(Collectors.toMap(p -> p.getEstagio().getId(), PedidoInterrupcao::getCriadoEm, (a, b) -> a));

        Instant agora = Instant.now(relogio);
        LocalDate hoje = LocalDate.ofInstant(agora, RegrasVaga.LUANDA);
        return lista.stream()
                .filter(e -> todos || (empresa ? emPreparacaoOuCurso(e) : visivelPorOmissao(e, avaliacaoPor.get(e.getId()),
                        supervisor ? fichaSubmetida(avaliacaoPor.get(e.getId()), fichaSubmetidaPor) : null)))
                .map(e -> item(e, registosPor.getOrDefault(e.getId(), List.of()), diasPor.getOrDefault(e.getId(), List.of()),
                        atividadesPor.getOrDefault(e.getId(), List.of()), avaliacaoPor.get(e.getId()), avaliacoesComRelatorio, relatorioDevolvido,
                        fichaSubmetida(avaliacaoPor.get(e.getId()), fichaSubmetidaPor), supervisor || empresa,
                        interrupcaoPor.get(e.getId()), hoje, agora))
                .toList();
    }

    private static Boolean fichaSubmetida(Avaliacao a, Map<Long, Boolean> submetidaPor) {
        return a == null ? null : submetidaPor.getOrDefault(a.getId(), false);
    }

    private static boolean emPreparacaoOuCurso(Estagio e) {
        return e.getEstado() == EstadoEstagio.EM_PREPARACAO || e.getEstado() == EstadoEstagio.EM_CURSO;
    }

    /** fichaSubmetida só conta para o supervisor (null para o orientador): a sua parte acaba com a ficha. */
    private static boolean visivelPorOmissao(Estagio e, Avaliacao a, Boolean fichaSubmetida) {
        if (e.getEstado() == EstadoEstagio.INTERROMPIDO) {
            return false;
        }
        if (e.getEstado() == EstadoEstagio.CONCLUIDO && Boolean.TRUE.equals(fichaSubmetida)) {
            return false;
        }
        return !(e.getEstado() == EstadoEstagio.CONCLUIDO && a != null && a.getEstado() == EstadoAvaliacao.FECHADA);
    }

    private AcompanhamentoResponse item(Estagio e, List<RegistoDiario> regs, List<DiaEspecial> especiais, List<Atividade> ativs,
                                        Avaliacao a, Set<Long> comRelatorio, Set<Long> devolvidos, Boolean fichaSubmetida,
                                        boolean daEmpresa, Instant interrupcaoPedidaEm, LocalDate hoje, Instant agora) {
        BigDecimal semanais = e.getHorasSemanais() == null ? BigDecimal.ZERO : e.getHorasSemanais();
        ResumoResponse resumo = e.getDataFim() == null ? null : ResumoEstagio.calcular(new ResumoEstagio.Dados(
                e.getInicioEfetivo(), e.getDataFim(), e.getInterrompidoEm(), e.getDiasTrabalho(), semanais,
                regs, especiais, ativs, 0), hoje, agora, propriedades);
        BigDecimal validadas = resumo == null ? BigDecimal.ZERO : resumo.horasValidadas();
        BigDecimal esperadas = resumo == null ? BigDecimal.ZERO : resumo.horasPrevistas();
        Double assiduidade = resumo == null ? null : resumo.assiduidade();

        String motivo = null;
        if (e.getEstado() == EstadoEstagio.EM_CURSO) {
            if (esperadas.signum() > 0 && validadas.compareTo(esperadas.multiply(FRACAO_HORAS)) < 0) {
                motivo = "HORAS";
            } else if (assiduidade != null && assiduidade < ASSIDUIDADE_MINIMA) {
                motivo = "ASSIDUIDADE";
            } else if (resumo != null
                    && resumo.atividades().naoEntregues() + resumo.atividades().rejeitadas() >= ATIVIDADES_EM_FALTA) {
                motivo = "ATIVIDADES";
            }
        }
        int porValidar = daEmpresa || e.isOrientadorAcompanha()
                ? (int) regs.stream().filter(r -> r.getEstado() == EstadoRegisto.SUBMETIDO).count() : 0;
        int atividadesPorValidar = daEmpresa || e.isOrientadorAcompanha()
                ? (int) ativs.stream().filter(x -> x.getEstado() == EstadoAtividade.SUBMETIDA).count() : 0;
        var u = e.getEstudante().getUsuario();
        return new AcompanhamentoResponse(
                e.getId(),
                new Ref(e.getEstudante().getId(), u == null ? null : u.getNomeCompleto()),
                e.getEstudante().getNumeroEstudante(),
                e.getEstudante().getCurso() == null ? null : e.getEstudante().getCurso().getNome(),
                e.getEmpresa() == null ? null : new Ref(e.getEmpresa().getId(), e.getEmpresa().getNome()),
                e.isExterno(),
                e.getEstado(),
                e.getDataInicio(),
                e.getDataFim(),
                validadas,
                previstasDoPeriodo(e, semanais),
                esperadas,
                assiduidade,
                porValidar,
                atividadesPorValidar,
                e.isExterno() && e.getHorarioConfirmadoEm() == null && e.getEstado() == EstadoEstagio.EM_PREPARACAO,
                a != null && comRelatorio.contains(a.getId()),
                a == null ? null : a.getEstado(),
                motivo != null,
                motivo,
                fichaSubmetida,
                e.getDataFim() == null || e.isSemAcompanhamento() || FichaDaEmpresa.dispensada(e) ? null
                        : Prazos.ficha(e.getDataFim(), propriedadesAvaliacao),
                e.getSupervisor() == null ? null : new Ref(e.getSupervisor().getId(),
                        e.getSupervisor().getUsuario() == null ? null : e.getSupervisor().getUsuario().getNomeCompleto()),
                e.getEstado() == EstadoEstagio.EM_PREPARACAO ? Pendencias.daPreparacao(e, ProntidaoPlano.pronto(e, hoje, ativs)) : List.of(),
                interrupcaoPedidaEm,
                e.isSemAcompanhamento(),
                e.getHorasDeclaradas(),
                a != null && devolvidos.contains(a.getId()),
                e.isInterno(),
                e.getSetor());
    }

    /** Horas semanais × dias do período (início efetivo, ou início, até ao fim) ÷ 7. */
    private static BigDecimal previstasDoPeriodo(Estagio e, BigDecimal semanais) {
        LocalDate inicio = e.getInicioEfetivo() != null ? e.getInicioEfetivo() : e.getDataInicio();
        if (inicio == null || e.getDataFim() == null || e.getDataFim().isBefore(inicio)) {
            return BigDecimal.ZERO;
        }
        long diasPeriodo = ChronoUnit.DAYS.between(inicio, e.getDataFim()) + 1;
        return semanais.multiply(BigDecimal.valueOf(diasPeriodo)).divide(BigDecimal.valueOf(7), 1, RoundingMode.HALF_UP);
    }

    private static <T> Map<Long, List<T>> agrupar(List<T> lista, Function<T, Long> chave) {
        return lista.stream().collect(Collectors.groupingBy(chave));
    }
}
