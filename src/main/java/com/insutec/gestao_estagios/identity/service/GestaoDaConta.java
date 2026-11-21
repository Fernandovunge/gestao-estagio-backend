package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.orientadores.repository.OrientadorRepository;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.supervisores.repository.SupervisorRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Quem gere uma conta (spec 2026-11-21): a empresa os seus supervisores; a coordenação os orientadores e estudantes
 * da sua instituição; o ADMIN responsáveis de empresas, contas da coordenação, outros ADMIN e estudantes (nunca a
 * própria conta).
 */
@Component
public class GestaoDaConta {

    private final UsuarioAtual usuarioAtual;
    private final SupervisorRepository supervisores;
    private final OrientadorRepository orientadores;
    private final EstudanteRepository estudantes;
    private final EmpresaRepository empresas;

    public GestaoDaConta(UsuarioAtual usuarioAtual, SupervisorRepository supervisores, OrientadorRepository orientadores,
                         EstudanteRepository estudantes, EmpresaRepository empresas) {
        this.usuarioAtual = usuarioAtual;
        this.supervisores = supervisores;
        this.orientadores = orientadores;
        this.estudantes = estudantes;
        this.empresas = empresas;
    }

    public boolean podeGerir(Usuario alvo, Authentication autor) {
        Usuario quem = usuarioAtual.usuario(autor);
        if (quem.getId().equals(alvo.getId())) {
            return false;
        }
        if (UsuarioAtual.temPapel(autor, "ADMIN")) {
            return empresas.findByUsuarioResponsavel_Id(alvo.getId()).isPresent()
                    || estudantes.existsById(alvo.getId())
                    || temPapel(alvo, "INSTITUICAO") || temPapel(alvo, "ADMIN");
        }
        if (UsuarioAtual.temPapel(autor, "INSTITUICAO")) {
            boolean mesmaInstituicao = quem.getInstituicao() != null && alvo.getInstituicao() != null
                    && Objects.equals(quem.getInstituicao().getId(), alvo.getInstituicao().getId());
            return mesmaInstituicao && (orientadores.existsById(alvo.getId()) || estudantes.existsById(alvo.getId()));
        }
        if (UsuarioAtual.temPapel(autor, "EMPRESA")) {
            return empresas.findByUsuarioResponsavel_Id(quem.getId())
                    .map(e -> supervisores.findByIdAndEmpresa_Id(alvo.getId(), e.getId()).isPresent())
                    .orElse(false);
        }
        return false;
    }

    private static boolean temPapel(Usuario u, String papel) {
        return u.getPapeis().stream().anyMatch(p -> papel.equals(p.getNome()));
    }
}
