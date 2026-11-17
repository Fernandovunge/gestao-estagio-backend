package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.falhas.FalhasService;
import com.insutec.gestao_estagios.falhas.TipoFalha;
import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeNaoEntregue;
import com.insutec.gestao_estagios.estagios.eventos.AtividadePrazoProximo;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.util.function.Predicate;

/**
 * Corre com as transições de hora a hora (spec 2026-11-15): fecha como não entregues as atividades
 * com o prazo passado e lembra, uma só vez, as que terminam nos próximos 2 dias. Idempotente.
 * Cada atividade é tratada na sua transação: um conflito (ex.: a empresa edita a mesma atividade) não
 * desfaz as outras; essa fica para a hora seguinte.
 */
@Component
public class PrazosAtividades {

    private static final Logger log = LoggerFactory.getLogger(PrazosAtividades.class);
    static final int DIAS_LEMBRETE = 2;

    private final AtividadeRepository atividades;
    private final HistoricoAtividades historico;
    private final ApplicationEventPublisher eventos;
    private final TransactionTemplate transacao;
    private final FalhasService falhas;
    private final Clock relogio;

    public PrazosAtividades(AtividadeRepository atividades, HistoricoAtividades historico,
                            ApplicationEventPublisher eventos, PlatformTransactionManager transacoes,
                            FalhasService falhas, Clock relogio) {
        this.falhas = falhas;
        this.atividades = atividades;
        this.historico = historico;
        this.eventos = eventos;
        this.transacao = new TransactionTemplate(transacoes);
        this.relogio = relogio;
    }

    public record Resultado(int naoEntregues, int lembretes) {
    }

    public Resultado processar() {
        LocalDate hoje = LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
        int naoEntregues = 0;
        for (Atividade a : atividades.porSubmeterAtrasadas(hoje)) {
            if (cada(a.getId(), x -> {
                if (!EstadoAtividade.ABERTOS.contains(x.getEstado()) || !x.getPrazo().isBefore(hoje)) return false;
                x.setEstado(EstadoAtividade.NAO_ENTREGUE);
                historico.registar(x, "NAO_ENTREGUE", null, null);
                eventos.publishEvent(new AtividadeNaoEntregue(x.getId()));
                return true;
            })) naoEntregues++;
        }
        int lembretes = 0;
        for (Atividade a : atividades.paraLembrar(hoje, hoje.plusDays(DIAS_LEMBRETE))) {
            if (cada(a.getId(), x -> {
                if (!EstadoAtividade.ABERTOS.contains(x.getEstado()) || x.isLembreteEnviado()) return false;
                x.setLembreteEnviado(true);
                eventos.publishEvent(new AtividadePrazoProximo(x.getId()));
                return true;
            })) lembretes++;
        }
        return new Resultado(naoEntregues, lembretes);
    }

    /** Volta a ler a atividade e aplica a mudança na sua transação; uma falha fica no log. */
    private boolean cada(Long id, Predicate<Atividade> mudar) {
        try {
            return Boolean.TRUE.equals(transacao.execute(s -> {
                Atividade x = atividades.findById(id).orElse(null);
                boolean mudou = x != null && mudar.test(x);
                if (mudou) atividades.flush();
                return mudou;
            }));
        } catch (RuntimeException ex) {
            log.warn("Atividade {}: o prazo não foi tratado: {}", id, ex.getMessage());
            falhas.registar(TipoFalha.ATIVIDADE_PRAZO, "atividade:" + id, "Prazo da atividade #" + id, ex.getMessage());
            return false;
        }
    }
}
