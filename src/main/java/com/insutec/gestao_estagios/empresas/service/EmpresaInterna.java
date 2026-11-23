package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.entity.TipoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A empresa da própria instituição, para os estágios internos (spec 2026-11-23, secção 2): uma por instituição, sem conta,
 * fora de todas as listas. Existe porque o estágio e a ficha oficial precisam de uma entidade (nome, tipo, localidade).
 */
@Service
public class EmpresaInterna {

    private final EmpresaRepository empresas;

    public EmpresaInterna(EmpresaRepository empresas) {
        this.empresas = empresas;
    }

    @Transactional
    public Empresa daInstituicao(Instituicao i) {
        String nif = nif(i);
        return empresas.findByNif(nif).orElseGet(() -> {
            Empresa e = new Empresa();
            // A sigla é o nome curto que se mostra ("INSUTEC · Departamento de Informática").
            e.setNome(i.getSigla() == null || i.getSigla().isBlank() ? i.getNome() : i.getSigla());
            e.setNif(nif);
            e.setEmailContacto(i.getEmailContacto() == null ? "" : i.getEmailContacto());
            e.setTelefone(i.getTelefone());
            e.setTipo(TipoEmpresa.PRIVADA);
            e.setSetorAtividade("Ensino");
            e.setLocalidade("Luanda");
            e.setEstadoAprovacao(EstadoAprovacaoEmpresa.INTERNA);
            e.setContaAtiva(false);
            return empresas.save(e);
        });
    }

    /** Não é um NIF real: só identifica a linha da instituição (o campo é obrigatório e único). */
    static String nif(Instituicao i) {
        return "INTERNA-" + i.getId();
    }
}
