package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.DiaEspecialLoteRequest;
import com.insutec.gestao_estagios.estagios.dto.DiaEspecialResponse;
import com.insutec.gestao_estagios.estagios.dto.TarefaLoteRequest;
import com.insutec.gestao_estagios.estagios.dto.TarefaResponse;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Ações de grupo: a mesma tarefa ou o mesmo dia especial em vários estágios.
 * Tudo ou nada: tenta todos e, se algum falhar, desfaz tudo e diz em quais e porquê (uma linha por estudante).
 */
@Service
public class LoteService {

    private final TarefaService tarefas;
    private final DiaEspecialService dias;
    private final AcessoEstagio acesso;

    public LoteService(TarefaService tarefas, DiaEspecialService dias, AcessoEstagio acesso) {
        this.tarefas = tarefas;
        this.dias = dias;
        this.acesso = acesso;
    }

    @Transactional
    public List<TarefaResponse> tarefas(TarefaLoteRequest r, Authentication autor) {
        return paraTodos(r.estagioIds(), id -> tarefas.criar(id, r.tarefa(), autor), autor);
    }

    @Transactional
    public List<DiaEspecialResponse> dias(DiaEspecialLoteRequest r, Authentication autor) {
        return paraTodos(r.estagioIds(), id -> dias.marcar(id, r.dia(), autor), autor);
    }

    private <T> List<T> paraTodos(List<Long> ids, Function<Long, T> acao, Authentication autor) {
        List<T> feitos = new ArrayList<>();
        List<String> falhas = new ArrayList<>();
        for (Long id : ids.stream().distinct().toList()) {
            try {
                feitos.add(acao.apply(id));
            } catch (RecursoNaoEncontradoException ex) {
                // Fora do alcance: sem revelar de quem é o estágio.
                falhas.add("Estágio " + id + ": " + ex.getMessage());
            } catch (RegraNegocioException | RecursoDuplicadoException ex) {
                falhas.add(nome(id, autor) + ": " + ex.getMessage());
            }
        }
        if (!falhas.isEmpty()) {
            throw new RegraNegocioException(String.join("\n", falhas));
        }
        return feitos;
    }

    private String nome(Long id, Authentication autor) {
        try {
            var u = acesso.paraLeitura(id, autor).getEstudante().getUsuario();
            return u == null || u.getNomeCompleto() == null ? "Estágio " + id : u.getNomeCompleto();
        } catch (RecursoNaoEncontradoException ex) {
            return "Estágio " + id;
        }
    }
}
