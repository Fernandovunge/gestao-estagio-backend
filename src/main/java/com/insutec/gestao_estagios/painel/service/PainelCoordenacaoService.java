package com.insutec.gestao_estagios.painel.service;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.service.AnoLetivoService;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Candidaturas;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.EstagiosPorTipo;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Pendentes;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.PorCurso;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Totais;
import com.insutec.gestao_estagios.painel.repository.ConsultasPainel;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Resumo do painel da coordenação, num só pedido. */
@Service
public class PainelCoordenacaoService {

    private static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");

    private final ConsultasPainel consultas;
    private final AnoLetivoService anoLetivo;
    private final ContaService contaService;

    public PainelCoordenacaoService(ConsultasPainel consultas, AnoLetivoService anoLetivo, ContaService contaService) {
        this.consultas = consultas;
        this.anoLetivo = anoLetivo;
        this.contaService = contaService;
    }

    @Transactional(readOnly = true)
    public PainelCoordenacaoResponse resumo(Authentication autor) {
        Long i = contaService.instituicaoDoAutor(autor).getId();
        Optional<AnoLetivo> ano = anoLetivo.ativo(i);
        // O ano letivo vai do primeiro dia às 00h00 ao último dia às 24h00, em Luanda.
        Instant de = ano.map(a -> a.getInicio().atStartOfDay(LUANDA).toInstant()).orElse(null);
        Instant ate = ano.map(a -> a.getFim().plusDays(1).atStartOfDay(LUANDA).toInstant()).orElse(null);

        Map<EstadoCandidatura, Long> porEstado = consultas.candidaturasPorEstado(i, de, ate);
        List<ConsultasPainel.Curso> cursos = consultas.cursosAtivos(i);
        Map<Long, Long> estudantes = consultas.estudantesAtivosPorCurso(i);
        Map<Long, Long> aptos = consultas.aptosPorCurso(i);
        Map<Long, Long> candidaturas = consultas.candidaturasPorCurso(i, de, ate);
        Map<Long, EstagiosPorTipo> estagios = consultas.estagiosPorCurso(i, de, ate);

        return new PainelCoordenacaoResponse(
                ano.map(anoLetivo::resposta).orElse(null),
                new Totais(cursos.size(), consultas.empresas(), consultas.empresasAprovadas()),
                new Candidaturas(n(porEstado, EstadoCandidatura.SUBMETIDA), n(porEstado, EstadoCandidatura.EM_ENTREVISTA),
                        n(porEstado, EstadoCandidatura.APROVADA), n(porEstado, EstadoCandidatura.CONFIRMADA)),
                new Pendentes(consultas.documentosPorEstado(i, EstadoDocumento.PENDENTE),
                        consultas.estagiosSemOrientador(i), consultas.pedidosInterrupcao(i)),
                cursos.stream().map(c -> {
                    EstagiosPorTipo e = estagios.getOrDefault(c.id(), EstagiosPorTipo.NENHUM);
                    return new PorCurso(c.id(), c.nome(), n(estudantes, c.id()), n(aptos, c.id()),
                            n(candidaturas, c.id()), e.total(), e);
                }).toList());
    }

    private static <K> long n(Map<K, Long> mapa, K chave) {
        return mapa.getOrDefault(chave, 0L);
    }
}
