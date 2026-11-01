package com.insutec.gestao_estagios.perfil;

import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import com.insutec.gestao_estagios.estudantes.service.PerfilEstudanteService;
import com.insutec.gestao_estagios.identity.entity.Papel;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.orientadores.dto.OrientadorResponse;
import com.insutec.gestao_estagios.orientadores.service.OrientadorService;
import com.insutec.gestao_estagios.perfil.dto.EmpresaResumo;
import com.insutec.gestao_estagios.perfil.dto.InstituicaoResumo;
import com.insutec.gestao_estagios.perfil.dto.MeResponse;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.supervisores.dto.SupervisorResponse;
import com.insutec.gestao_estagios.supervisores.service.SupervisorService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.stream.Collectors;

@Service
public class MeService {

    private final UsuarioAtual usuarioAtual;
    private final PerfilEstudanteService perfilService;
    private final OrientadorService orientadorService;
    private final SupervisorService supervisorService;
    private final EmpresaRepository empresaRepository;
    private final com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo externo;

    public MeService(UsuarioAtual usuarioAtual,
                     PerfilEstudanteService perfilService,
                     OrientadorService orientadorService,
                     SupervisorService supervisorService,
                     EmpresaRepository empresaRepository,
                     com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo externo) {
        this.usuarioAtual = usuarioAtual;
        this.perfilService = perfilService;
        this.orientadorService = orientadorService;
        this.supervisorService = supervisorService;
        this.empresaRepository = empresaRepository;
        this.externo = externo;
    }

    @Transactional(readOnly = true)
    public MeResponse obter(Authentication autenticacao) {
        Usuario usuario = usuarioAtual.usuario(autenticacao);
        Set<String> papeis = usuario.getPapeis().stream().map(Papel::getNome).collect(Collectors.toSet());

        PerfilEstudanteResponse estudante = papeis.contains("ESTUDANTE")
                ? perfilService.obterDoEstudante(usuario.getId()) : null;
        OrientadorResponse orientador = papeis.contains("ORIENTADOR")
                ? orientadorService.obterResumo(usuario.getId()) : null;
        SupervisorResponse supervisor = papeis.contains("SUPERVISOR")
                ? supervisorService.obterResumo(usuario.getId()) : null;

        EmpresaResumo empresa = null;
        if (papeis.contains("EMPRESA")) {
            empresa = empresaRepository.findByUsuarioResponsavel_Id(usuario.getId())
                    .map(EmpresaResumo::de).orElse(null);
        } else if (supervisor != null) {
            empresa = empresaRepository.findById(supervisor.empresaId())
                    .map(EmpresaResumo::de).orElse(null);
        }

        Instituicao inst = usuario.getInstituicao();
        InstituicaoResumo instituicao = inst == null ? null
                : new InstituicaoResumo(inst.getId(), inst.getNome(), inst.getSigla());

        // Com um estágio externo, o frontend esconde as vagas e as candidaturas.
        MeResponse.EstagioExternoResumo estagioExterno = papeis.contains("ESTUDANTE")
                ? externo.estado(usuario.getId()).map(e -> new MeResponse.EstagioExternoResumo(e.name())).orElse(null)
                : null;

        return new MeResponse(usuario.getId(), usuario.getNomeCompleto(), usuario.getEmail(),
                papeis, instituicao, estudante, orientador, supervisor, empresa, estagioExterno);
    }
}
