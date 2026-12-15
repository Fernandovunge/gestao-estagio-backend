package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import com.insutec.gestao_estagios.supervisores.entity.Supervisor;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.springframework.beans.BeanUtils;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumSet;

import static com.insutec.gestao_estagios.apoio.Fabrica.instituicao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import com.insutec.gestao_estagios.estagios.entity.LocalEstagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;

/** Objetos de domínio para os testes do estágio. */
public final class CenarioEstagio {

    public static final Instituicao INSUTEC = instituicao(1, "INSUTEC");
    public static final Instituicao OUTRA = instituicao(2, "OUTRA");

    private CenarioEstagio() {
    }

    /** Relógio fixo; ex.: relogio("2026-11-11T10:00:00Z"). */
    public static Clock relogio(String instante) {
        return Clock.fixed(Instant.parse(instante), ZoneOffset.UTC);
    }

    public static Empresa empresa(long id) {
        Empresa e = new Empresa();
        e.setId(id);
        e.setNome("Empresa " + id);
        return e;
    }

    public static Estudante estudante(long id) {
        Estudante e = new Estudante(usuario(id, "aluno" + id + "@x.ao", "ESTUDANTE"), "INF" + id);
        e.setId(id);
        e.setInstituicao(INSUTEC);
        return e;
    }

    public static Supervisor supervisor(long id, Empresa empresa) {
        Supervisor s = BeanUtils.instantiateClass(Supervisor.class);
        ReflectionTestUtils.setField(s, "id", id);
        ReflectionTestUtils.setField(s, "usuario", usuario(id, "sup" + id + "@x.ao", "SUPERVISOR"));
        ReflectionTestUtils.setField(s, "empresa", empresa);
        return s;
    }

    public static Orientador orientador(long id, Instituicao instituicao) {
        Orientador o = BeanUtils.instantiateClass(Orientador.class);
        ReflectionTestUtils.setField(o, "id", id);
        var u = usuario(id, "ori" + id + "@x.ao", "ORIENTADOR");
        u.setInstituicao(instituicao);
        ReflectionTestUtils.setField(o, "usuario", u);
        return o;
    }

    public static Vaga vaga(long id, Empresa empresa) {
        Vaga v = new Vaga();
        v.setId(id);
        v.setTitulo("Vaga " + id);
        v.setEmpresa(empresa);
        return v;
    }

    /** Estágio novo (em preparação) do estudante 10 na empresa 3. */
    public static Estagio estagio(long id) {
        Empresa empresa = empresa(3);
        Estagio e = new Estagio();
        e.setId(id);
        e.setEstudante(estudante(10));
        e.setEmpresa(empresa);
        e.setVaga(vaga(5, empresa));
        e.setEstado(EstadoEstagio.EM_PREPARACAO);
        e.setConfirmadoEm(Instant.parse("2026-10-20T10:00:00Z"));
        return e;
    }

    /** Estágio externo (sem vaga nem candidatura), orientador 30, horário seg–sex 09:00–17:00 por confirmar. */
    public static Estagio estagioExterno(long id) {
        Estagio e = estagioPronto(id, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 4, 30));
        e.setVaga(null);
        e.setSupervisor(null);
        e.setExterno(true);
        e.setHoraEntrada(java.time.LocalTime.of(9, 0));
        return e;
    }

    /** Estágio pronto: supervisor 20, orientador 30, datas, 40 h, seg–sex. */
    public static Estagio estagioPronto(long id, LocalDate inicio, LocalDate fim) {
        Estagio e = estagio(id);
        e.setSupervisor(supervisor(20, e.getEmpresa()));
        e.setOrientador(orientador(30, INSUTEC));
        e.setDataInicio(inicio);
        e.setDataFim(fim);
        e.setHorasSemanais(new java.math.BigDecimal("40"));
        e.setHoraEntrada(java.time.LocalTime.of(8, 0));
        e.setHoraSaida(java.time.LocalTime.of(17, 0));
        e.setPausaMinutos(60);
        e.setModalidade(Modalidade.PRESENCIAL);
        e.setLocal(new LocalEstagio(-8.8147, 13.2302, 300));
        e.setDiasTrabalho(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
        return e;
    }

    /** Estágio em curso desde o início (início efetivo = início). */
    public static Estagio estagioEmCurso(long id, LocalDate inicio, LocalDate fim) {
        Estagio e = estagioPronto(id, inicio, fim);
        e.setEstado(EstadoEstagio.EM_CURSO);
        e.setInicioEfetivo(inicio);
        return e;
    }

    public static Candidatura candidaturaConfirmada(long id) {
        Empresa empresa = empresa(3);
        Candidatura c = Candidatura.nova(vaga(5, empresa), estudante(10), null, null);
        ReflectionTestUtils.setField(c, "id", id);
        return c;
    }
}
