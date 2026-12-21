package com.insutec.gestao_estagios.anoletivo.service;

import com.insutec.gestao_estagios.anoletivo.dto.AnoLetivoRequest;
import com.insutec.gestao_estagios.anoletivo.dto.AnoLetivoResponse;
import com.insutec.gestao_estagios.anoletivo.dto.EtapaRequest;
import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.entity.EtapaAnoLetivo;
import com.insutec.gestao_estagios.anoletivo.entity.TipoEtapa;
import com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Calendário do ano letivo: datas de cada etapa e etapa em que estamos hoje (em Luanda). */
@Service
public class AnoLetivoService {

    private static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");

    private final AnoLetivoRepository repositorio;
    private final ContaService contaService;
    private final Clock relogio;

    public AnoLetivoService(AnoLetivoRepository repositorio, ContaService contaService, Clock relogio) {
        this.repositorio = repositorio;
        this.contaService = contaService;
        this.relogio = relogio;
    }

    public LocalDate hoje() {
        return LocalDate.now(relogio.withZone(LUANDA));
    }

    /** A etapa que contém o dia; havendo várias (sobrepostas), a que começou mais tarde. */
    public static Optional<EtapaAnoLetivo> etapaAtual(AnoLetivo ano, LocalDate dia) {
        return ano.getEtapas().stream()
                .filter(e -> e.contem(dia))
                .max(Comparator.comparing(EtapaAnoLetivo::getInicio));
    }

    public AnoLetivoResponse resposta(AnoLetivo ano) {
        LocalDate hoje = hoje();
        return AnoLetivoResponse.de(ano, etapaAtual(ano, hoje).orElse(null), hoje);
    }

    @Transactional(readOnly = true)
    public Optional<AnoLetivo> ativo(Long instituicaoId) {
        return repositorio.findByInstituicao_IdAndAtivoTrue(instituicaoId);
    }

    @Transactional(readOnly = true)
    public AnoLetivoResponse atual(Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        return ativo(instituicaoId).map(this::resposta)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Não há um ano letivo ativo."));
    }

    @Transactional(readOnly = true)
    public List<AnoLetivoResponse> listar(Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        return repositorio.findByInstituicao_IdOrderByInicioDesc(instituicaoId).stream().map(this::resposta).toList();
    }

    /** O primeiro ano letivo da instituição fica logo ativo; os seguintes ativam-se à parte. */
    @Transactional
    public AnoLetivoResponse criar(AnoLetivoRequest pedido, Authentication autor) {
        Instituicao instituicao = contaService.instituicaoDoAutor(autor);
        String designacao = pedido.designacao().trim();
        if (repositorio.existsByInstituicao_IdAndDesignacao(instituicao.getId(), designacao)) {
            throw new RecursoDuplicadoException("Já existe o ano letivo " + designacao + ".");
        }
        AnoLetivo ano = novo(instituicao, pedido);
        ano.setAtivo(repositorio.findByInstituicao_IdAndAtivoTrue(instituicao.getId()).isEmpty());
        return resposta(repositorio.save(ano));
    }

    @Transactional
    public AnoLetivoResponse atualizar(Long id, AnoLetivoRequest pedido, Authentication autor) {
        AnoLetivo ano = daInstituicao(id, autor);
        String designacao = pedido.designacao().trim();
        if (repositorio.existsByInstituicao_IdAndDesignacaoAndIdNot(ano.getInstituicao().getId(), designacao, id)) {
            throw new RecursoDuplicadoException("Já existe o ano letivo " + designacao + ".");
        }
        validar(pedido);
        ano.setDesignacao(designacao);
        ano.setInicio(pedido.inicio());
        ano.setFim(pedido.fim());
        ano.setMetaColocacao(pedido.metaColocacao());
        ano.setMetaColocacaoData(pedido.metaColocacaoData());
        ano.setNotasFechadasAte(pedido.notasFechadasAte());
        Map<TipoEtapa, EtapaRequest> porTipo = new EnumMap<>(TipoEtapa.class);
        pedido.etapas().forEach(e -> porTipo.put(e.tipo(), e));
        for (EtapaAnoLetivo etapa : ano.getEtapas()) {
            EtapaRequest nova = porTipo.remove(etapa.getTipo());
            etapa.setInicio(nova.inicio());
            etapa.setFim(nova.fim());
        }
        porTipo.values().forEach(e -> ano.getEtapas().add(etapa(ano, e)));
        return resposta(repositorio.save(ano));
    }

    @Transactional
    public AnoLetivoResponse ativar(Long id, Authentication autor) {
        AnoLetivo ano = daInstituicao(id, autor);
        repositorio.findByInstituicao_IdAndAtivoTrue(ano.getInstituicao().getId())
                .filter(a -> !a.getId().equals(ano.getId()))
                .ifPresent(a -> {
                    a.setAtivo(false);
                    repositorio.saveAndFlush(a);
                });
        ano.setAtivo(true);
        return resposta(repositorio.save(ano));
    }

    static AnoLetivo novo(Instituicao instituicao, AnoLetivoRequest pedido) {
        validar(pedido);
        AnoLetivo ano = new AnoLetivo();
        ano.setInstituicao(instituicao);
        ano.setDesignacao(pedido.designacao().trim());
        ano.setInicio(pedido.inicio());
        ano.setFim(pedido.fim());
        ano.setMetaColocacao(pedido.metaColocacao());
        ano.setMetaColocacaoData(pedido.metaColocacaoData());
        ano.setNotasFechadasAte(pedido.notasFechadasAte());
        pedido.etapas().forEach(e -> ano.getEtapas().add(etapa(ano, e)));
        ano.getEtapas().sort(Comparator.comparing(EtapaAnoLetivo::getInicio));
        return ano;
    }

    private static EtapaAnoLetivo etapa(AnoLetivo ano, EtapaRequest e) {
        EtapaAnoLetivo etapa = new EtapaAnoLetivo();
        etapa.setAnoLetivo(ano);
        etapa.setTipo(e.tipo());
        etapa.setInicio(e.inicio());
        etapa.setFim(e.fim());
        return etapa;
    }

    /** Uma etapa de cada tipo, com início ≤ fim e dentro do ano letivo. */
    private static void validar(AnoLetivoRequest pedido) {
        if (pedido.inicio().isAfter(pedido.fim())) {
            throw new RegraNegocioException("O ano letivo começa depois de terminar.");
        }
        Integer meta = pedido.metaColocacao();
        if (meta != null && (meta < 1 || meta > 100)) {
            throw new RegraNegocioException("A meta de colocação tem de estar entre 1% e 100%.");
        }
        LocalDate dataMeta = pedido.metaColocacaoData();
        if (dataMeta != null && (dataMeta.isBefore(pedido.inicio()) || dataMeta.isAfter(pedido.fim()))) {
            throw new RegraNegocioException("A data da meta tem de ficar dentro do ano letivo.");
        }
        LocalDate notas = pedido.notasFechadasAte();
        if (notas != null && (notas.isBefore(pedido.inicio()) || notas.isAfter(pedido.fim()))) {
            throw new RegraNegocioException("A data das notas fechadas tem de ficar dentro do ano letivo.");
        }
        Map<TipoEtapa, EtapaRequest> porTipo = new EnumMap<>(TipoEtapa.class);
        for (EtapaRequest e : pedido.etapas()) {
            if (porTipo.put(e.tipo(), e) != null) {
                throw new RegraNegocioException("A etapa \"" + e.tipo().nome() + "\" está repetida.");
            }
        }
        for (TipoEtapa tipo : TipoEtapa.values()) {
            EtapaRequest e = porTipo.get(tipo);
            if (e == null) {
                throw new RegraNegocioException("Falta a etapa \"" + tipo.nome() + "\".");
            }
            if (e.inicio().isAfter(e.fim())) {
                throw new RegraNegocioException("A etapa \"" + tipo.nome() + "\" começa depois de terminar.");
            }
            if (e.inicio().isBefore(pedido.inicio()) || e.fim().isAfter(pedido.fim())) {
                throw new RegraNegocioException(
                        "As datas da etapa \"" + tipo.nome() + "\" têm de estar dentro do ano letivo.");
            }
        }
    }

    private AnoLetivo daInstituicao(Long id, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        return repositorio.findByIdAndInstituicao_Id(id, instituicaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Ano letivo não encontrado."));
    }
}
