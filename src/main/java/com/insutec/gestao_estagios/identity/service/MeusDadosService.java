package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.dto.MeusDadosRequest;
import com.insutec.gestao_estagios.identity.dto.MeusDadosResponse;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import com.insutec.gestao_estagios.orientadores.repository.OrientadorRepository;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.shared.validacao.Telefone;
import com.insutec.gestao_estagios.shared.validacao.Texto;
import com.insutec.gestao_estagios.supervisores.entity.Supervisor;
import com.insutec.gestao_estagios.supervisores.repository.SupervisorRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** "A minha conta": cada pessoa mantém os seus dados não críticos (spec 2026-11-21). */
@Service
public class MeusDadosService {

    static final String NAO_SE_APLICA = "Este campo não se aplica à sua conta.";
    /** O papel que decide os campos próprios, do mais específico para o mais geral. */
    private static final List<String> PAPEIS = List.of("ESTUDANTE", "SUPERVISOR", "ORIENTADOR", "EMPRESA", "INSTITUICAO", "ADMIN");

    private final UsuarioAtual usuarioAtual;
    private final SupervisorRepository supervisores;
    private final OrientadorRepository orientadores;
    private final EstudanteRepository estudantes;
    private final AlteracaoEmailConsulta emailPendente;

    public MeusDadosService(UsuarioAtual usuarioAtual, SupervisorRepository supervisores,
                            OrientadorRepository orientadores, EstudanteRepository estudantes,
                            AlteracaoEmailConsulta emailPendente) {
        this.usuarioAtual = usuarioAtual;
        this.supervisores = supervisores;
        this.orientadores = orientadores;
        this.estudantes = estudantes;
        this.emailPendente = emailPendente;
    }

    @Transactional(readOnly = true)
    public MeusDadosResponse obter(Authentication autor) {
        return resposta(usuarioAtual.usuario(autor), papel(autor));
    }

    @Transactional
    public MeusDadosResponse gravar(MeusDadosRequest r, Authentication autor) {
        Usuario u = usuarioAtual.usuario(autor);
        String papel = papel(autor);
        boolean supervisor = papel.equals("SUPERVISOR");
        boolean estudante = papel.equals("ESTUDANTE");
        if ((!supervisor && Texto.opcional(r.formacao()) != null)
                || (!estudante && (Texto.opcional(r.emergenciaNome()) != null
                || Texto.opcional(r.emergenciaParentesco()) != null || Texto.opcional(r.emergenciaTelefone()) != null))) {
            throw new RegraNegocioException(NAO_SE_APLICA);
        }
        u.setTelefone(Telefone.normalizar(r.telefone()));
        if (supervisor) {
            supervisores.findById(u.getId()).ifPresent(s -> s.setFormacao(Texto.opcional(r.formacao())));
        }
        if (estudante) {
            estudantes.findById(u.getId()).ifPresent(e -> {
                e.setEmergenciaNome(Texto.opcional(r.emergenciaNome()));
                e.setEmergenciaParentesco(Texto.opcional(r.emergenciaParentesco()));
                e.setEmergenciaTelefone(Telefone.normalizar(r.emergenciaTelefone()));
            });
        }
        return resposta(u, papel);
    }

    private static String papel(Authentication autor) {
        return PAPEIS.stream().filter(p -> UsuarioAtual.temPapel(autor, p)).findFirst().orElse("ADMIN");
    }

    private MeusDadosResponse resposta(Usuario u, String papel) {
        Supervisor s = papel.equals("SUPERVISOR") ? supervisores.findById(u.getId()).orElse(null) : null;
        Orientador o = papel.equals("ORIENTADOR") ? orientadores.findById(u.getId()).orElse(null) : null;
        Estudante e = papel.equals("ESTUDANTE") ? estudantes.findById(u.getId()).orElse(null) : null;
        return new MeusDadosResponse(
                u.getNomeCompleto(), u.getEmail(), emailPendente.pendente(u.getId()).orElse(null), u.getTelefone(), papel,
                s == null ? null : s.getFormacao(),
                s == null ? null : s.getDepartamento(),
                s == null ? null : s.getCargo(),
                o == null ? null : o.getAreaEspecialidade(),
                e == null ? null : e.getEmergenciaNome(),
                e == null ? null : e.getEmergenciaParentesco(),
                e == null ? null : e.getEmergenciaTelefone(),
                e == null ? null : e.getTurma(),
                e == null || e.getTurno() == null ? null : e.getTurno().name());
    }
}
