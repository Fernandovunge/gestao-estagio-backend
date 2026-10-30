package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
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

    public DocumentacaoService(TipoDocumentoRepository tipoRepository,
                               DocumentoEstudanteRepository documentoRepository,
                               EstudanteRepository estudanteRepository) {
        this.tipoRepository = tipoRepository;
        this.documentoRepository = documentoRepository;
        this.estudanteRepository = estudanteRepository;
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
        List<String> porConfirmar = new ArrayList<>();
        boolean obrigatorioPorConfirmar = false;
        boolean obrigatorioRejeitado = false;
        boolean todosValidados = true;

        for (TipoDocumento tipo : tipos) {
            boolean obrigatorio = Boolean.TRUE.equals(tipo.getObrigatorio());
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
            // Documento do INSUTEC: só conta como entregue depois de o estudante o confirmar.
            if (estado == EstadoDocumento.POR_CONFIRMAR || estado == EstadoDocumento.CONTESTADO) {
                porConfirmar.add(tipo.getNome());
                obrigatorioPorConfirmar = true;
            }
            if (estado != EstadoDocumento.VALIDADO) {
                todosValidados = false;
            }
        }

        return new SituacaoDocumental(
                emFalta.isEmpty() && !obrigatorioRejeitado && !obrigatorioPorConfirmar,
                todosValidados,
                List.copyOf(emFalta), List.copyOf(pendentes), List.copyOf(rejeitados), List.copyOf(porConfirmar));
    }
}
