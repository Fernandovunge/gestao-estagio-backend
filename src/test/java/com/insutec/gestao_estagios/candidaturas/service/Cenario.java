package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.entity.OrigemTransicao;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.ZoneId;

import static com.insutec.gestao_estagios.apoio.Fabrica.instituicao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;

/** Objetos de domínio para os testes de candidaturas. */
final class Cenario {

    static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");
    static final Instituicao INSUTEC = instituicao(1, "INSUTEC");

    private Cenario() {
    }

    static Empresa empresa(long id) {
        Empresa e = new Empresa();
        e.setId(id);
        e.setNome("Empresa " + id);
        e.setContaAtiva(true);
        e.setEstadoAprovacao(EstadoAprovacaoEmpresa.APROVADA);
        return e;
    }

    static Vaga vaga(long id, Empresa empresa, int lugares) {
        Vaga v = new Vaga();
        v.setId(id);
        v.setTitulo("Vaga " + id);
        v.setEmpresa(empresa);
        v.setEstado(EstadoVaga.PUBLICADA);
        v.setNumeroVagas(lugares);
        v.setDataLimiteCandidatura(LocalDate.now(LUANDA).plusDays(10));
        return v;
    }

    static Estudante estudante(long id) {
        Estudante e = new Estudante(usuario(id, "aluno" + id + "@x.ao", "ESTUDANTE"), "INF" + id);
        e.setId(id);
        e.setInstituicao(INSUTEC);
        return e;
    }

    static Candidatura candidatura(long id, Vaga vaga, Estudante estudante, EstadoCandidatura estado) {
        Candidatura c = Candidatura.nova(vaga, estudante, null, estudante.getUsuario());
        ReflectionTestUtils.setField(c, "id", id);
        if (estado != EstadoCandidatura.SUBMETIDA) {
            if (estado == EstadoCandidatura.EM_ENTREVISTA || estado == EstadoCandidatura.APROVADA
                    || estado == EstadoCandidatura.REPROVADA) {
                c.mudarPara(EstadoCandidatura.EM_ENTREVISTA, "x", OrigemTransicao.EMPRESA, null, null);
            }
            if (estado == EstadoCandidatura.APROVADA || estado == EstadoCandidatura.REPROVADA) {
                if (estado == EstadoCandidatura.APROVADA) {
                    c.mudarPara(EstadoCandidatura.APROVADA, "x", OrigemTransicao.EMPRESA, null, null);
                } else {
                    c.mudarPara(EstadoCandidatura.REPROVADA, "x", OrigemTransicao.EMPRESA, null, null);
                }
            } else if (estado != EstadoCandidatura.EM_ENTREVISTA) {
                ReflectionTestUtils.setField(c, "estado", estado);
            }
        }
        return c;
    }
}
