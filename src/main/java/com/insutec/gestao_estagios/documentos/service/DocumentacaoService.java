package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.AplicaA;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.documentos.repository.TipoDocumentoRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Regras documentais:
 * - pode candidatar-se: todos os obrigatórios ativos entregues e nenhum rejeitado;
 * - documentos validados: todos os obrigatórios ativos validados.
 * Tipos desativados não contam.
 */
@Service
public class DocumentacaoService {

    private final TipoDocumentoRepository tipoRepository;
    private final DocumentoEstudanteRepository documentoRepository;
    private final EstudanteRepository estudanteRepository;
    private final FaseEstudante faseEstudante;

    public DocumentacaoService(TipoDocumentoRepository tipoRepository,
                               DocumentoEstudanteRepository documentoRepository,
                               EstudanteRepository estudanteRepository,
                               FaseEstudante faseEstudante) {
        this.tipoRepository = tipoRepository;
        this.documentoRepository = documentoRepository;
        this.estudanteRepository = estudanteRepository;
        this.faseEstudante = faseEstudante;
    }

    @Transactional(readOnly = true)
    public SituacaoDocumental situacao(Long estudanteId) {
        Estudante estudante = estudanteRepository.findById(estudanteId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estudante não encontrado."));

        List<TipoDocumento> tipos = tipoRepository
                .findByInstituicao_IdAndAtivoTrueOrderByNome(estudante.getInstituicao().getId());
        Map<Long, DocumentoEstudante> porTipo = documentoRepository.findByEstudante_Id(estudanteId)
                .stream()
                .collect(Collectors.toMap(d -> d.getTipoDocumento().getId(), Function.identity(),
                        (a, b) -> a));

        List<String> emFalta = new ArrayList<>();
        List<String> pendentes = new ArrayList<>();
        List<String> rejeitados = new ArrayList<>();
        boolean obrigatorioRejeitado = false;
        boolean todosValidados = true;

        FaseEstudante.Fase fase = null;
        for (TipoDocumento tipo : tipos) {
            boolean obrigatorio = Boolean.TRUE.equals(tipo.getObrigatorio());
            // Um obrigatório que não se aplica à fase do estudante não conta para nada (nem aparece na lista).
            if (obrigatorio && tipo.getAplicaA() != AplicaA.TODOS) {
                if (fase == null) fase = faseEstudante.de(estudanteId);
                if (!tipo.getAplicaA().aplica(fase)) continue;
            }
            DocumentoEstudante documento = porTipo.get(tipo.getId());
            EstadoDocumento estado = documento == null ? null : documento.getEstado();

            if (estado == EstadoDocumento.PENDENTE) {
                pendentes.add(tipo.getNome());
            } else if (estado == EstadoDocumento.REJEITADO) {
                rejeitados.add(tipo.getNome());
            }

            if (!obrigatorio) {
                continue;
            }
            if (documento == null) {
                emFalta.add(tipo.getNome());
            }
            if (estado == EstadoDocumento.REJEITADO) {
                obrigatorioRejeitado = true;
            }
            if (estado != EstadoDocumento.VALIDADO) {
                todosValidados = false;
            }
        }

        return new SituacaoDocumental(
                emFalta.isEmpty() && !obrigatorioRejeitado,
                todosValidados,
                List.copyOf(emFalta), List.copyOf(pendentes), List.copyOf(rejeitados));
    }
}
