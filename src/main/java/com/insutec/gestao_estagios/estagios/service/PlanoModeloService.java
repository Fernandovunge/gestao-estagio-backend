package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloRequest;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloResponse;
import com.insutec.gestao_estagios.estagios.entity.PlanoModelo;
import com.insutec.gestao_estagios.estagios.entity.PlanoModeloAtividade;
import com.insutec.gestao_estagios.estagios.repository.PlanoModeloRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/** Modelos de plano de atividades da empresa (spec 2026-11-15). Editar um modelo não toca nos estágios. */
@Service
public class PlanoModeloService {

    static final String NAO_ENCONTRADO = "Modelo não encontrado.";
    static final String NOME_EM_USO = "Já existe um modelo ativo com este nome.";

    private final PlanoModeloRepository repositorio;
    private final EmpresaAtual empresaAtual;
    private final Clock relogio;

    public PlanoModeloService(PlanoModeloRepository repositorio, EmpresaAtual empresaAtual, Clock relogio) {
        this.repositorio = repositorio;
        this.empresaAtual = empresaAtual;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public List<PlanoModeloResponse> listar(Boolean ativo, Authentication autor) {
        return repositorio.daEmpresa(empresaAtual.obter(autor).getId(), ativo).stream()
                .map(PlanoModeloService::paraResponse).toList();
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
        return paraResponse(repositorio.save(m));
    }

    @Transactional
    public PlanoModeloResponse atualizar(Long id, PlanoModeloRequest r, Authentication autor) {
        PlanoModelo m = daEmpresa(id, autor);
        if (m.isAtivo()) {
            exigirNomeLivre(m.getEmpresa().getId(), r.nome(), m.getId());
        }
        preencher(m, r);
        return paraResponse(repositorio.saveAndFlush(m));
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
        m.setAtualizadoEm(Instant.now(relogio));
        m.getAtividades().clear();
        int ordem = 1;
        for (PlanoModeloRequest.Item i : r.atividades()) {
            PlanoModeloAtividade a = new PlanoModeloAtividade();
            a.setModelo(m);
            a.setOrdem(ordem++);
            a.setTitulo(i.titulo().trim());
            a.setDescricao(vazioParaNull(i.descricao()));
            a.setDiaPrazo(i.diaPrazo());
            m.getAtividades().add(a);
        }
    }

    private static String vazioParaNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    static PlanoModeloResponse paraResponse(PlanoModelo m) {
        return new PlanoModeloResponse(m.getId(), m.getNome(), m.getDescricao(), m.isAtivo(),
                m.getAtividades().stream().map(a -> new PlanoModeloResponse.Item(
                        a.getId(), a.getOrdem(), a.getTitulo(), a.getDescricao(), a.getDiaPrazo())).toList(),
                m.getAtualizadoEm());
    }
}
