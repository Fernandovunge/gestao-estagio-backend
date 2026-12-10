package com.insutec.gestao_estagios.vagas;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.vagas.dto.EditarVagaRequest;
import com.insutec.gestao_estagios.vagas.dto.RegistrarVagaRequest;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.service.AlteracoesCriticasException;
import com.insutec.gestao_estagios.vagas.service.EdicaoVagaService;
import com.insutec.gestao_estagios.vagas.service.VagaService;
import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Requisitos obrigatórios da vaga (fase de elegibilidade da monografia, spec 2026-12-10). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class VagaRequisitosObrigatoriosIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_vaga_requisitos";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager em;
    @Autowired private VagaService vagas;
    @Autowired private EdicaoVagaService edicao;
    @Autowired private CandidaturaRepository candidaturas;
    @Autowired private Validator validador;

    private Authentication empresa;
    private int seq;

    @BeforeEach
    void preparar() {
        long usuario = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values ('Empresa', ?, 'hash', true, true, false, now(), now()) returning id""", Long.class,
                "vro" + System.nanoTime() + "@x.ao");
        jdbc.update("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, usuario_responsavel_id,
                                     criado_em, atualizado_em)
                values ('Empresa', ?, ?, 'APROVADA', true, ?, now(), now())""",
                "NIF" + usuario, "vro" + usuario + "@x.ao", usuario);
        empresa = autenticacao(usuario, "EMPRESA");
    }

    private long empresaId() {
        return jdbc.queryForObject("select id from empresa where usuario_responsavel_id = ?", Long.class,
                Long.valueOf(empresa.getName()));
    }

    private static RegistrarVagaRequest registar(Boolean soCursos, Short ano, Boolean modalidadeExigida) {
        return new RegistrarVagaRequest("Estágio web", "Descrição", null, "Informática", "PRESENCIAL", "Luanda", 2,
                LocalDate.now().plusDays(30), soCursos, ano, modalidadeExigida);
    }

    private static EditarVagaRequest editar(Short ano, Boolean confirmar) {
        return new EditarVagaRequest("Estágio web", "Descrição", null, "Informática", "PRESENCIAL", "Luanda", 2,
                LocalDate.now().plusDays(30), confirmar, null, null, false, ano, false);
    }

    private long vagaPublicada() {
        long id = jdbc.queryForObject("""
                insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, localizacao, numero_vagas,
                                  data_limite_candidatura, estado, data_publicacao)
                values (?, 'Estágio web', 'Descrição', 'Informática', 'PRESENCIAL', 'Luanda', 2, current_date + 30,
                        'PUBLICADA', now()) returning id""", Long.class, empresaId());
        em.clear();
        return id;
    }

    private long candidato(long vagaId, int ano) {
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values ('Ana', ?, 'hash', true, true, false, ?, now(), now()) returning id""", Long.class,
                "vro" + (++seq) + System.nanoTime() + "@x.ao", inst);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id, ano_curricular) values (?, ?, ?, ?)",
                id, "N" + id, inst, ano);
        return jdbc.queryForObject("""
                insert into candidatura (vaga_id, estudante_id, estado, elegivel, compatibilidade)
                values (?, ?, 'SUBMETIDA', true, ?) returning id""", Long.class, vagaId, id, ano == 3 ? 90 : 50);
    }

    @Test
    void vagaGravaRequisitosObrigatorios() {
        VagaResponse criada = vagas.registarVaga(registar(true, (short) 4, true), empresa);
        assertThat(criada.soCursosIndicados()).isTrue();
        assertThat(criada.anoMinimo()).isEqualTo((short) 4);
        assertThat(criada.modalidadeExigida()).isTrue();

        VagaResponse editada = edicao.editar(criada.id(), editar((short) 5, null), empresa);
        assertThat(editada.soCursosIndicados()).isFalse();
        assertThat(editada.anoMinimo()).isEqualTo((short) 5);
        assertThat(editada.modalidadeExigida()).isFalse();

        em.flush();
        em.clear();
        assertThat(edicao.obterMinha(criada.id(), empresa).anoMinimo()).isEqualTo((short) 5);
    }

    @Test
    void semRequisitosFicaSemNada() {
        VagaResponse criada = vagas.registarVaga(registar(null, null, null), empresa);
        assertThat(criada.soCursosIndicados()).isFalse();
        assertThat(criada.anoMinimo()).isNull();
        assertThat(criada.modalidadeExigida()).isFalse();
    }

    @Test
    void anoMinimoForaDoIntervalo() {
        Set<ConstraintViolation<RegistrarVagaRequest>> erros = validador.validate(registar(false, (short) 6, false));
        assertThat(erros).extracting(ConstraintViolation::getMessage).containsExactly("O ano mínimo deve estar entre 1 e 5.");
        assertThat(validador.validate(editar((short) 0, null))).extracting(ConstraintViolation::getMessage)
                .containsExactly("O ano mínimo deve estar entre 1 e 5.");
    }

    @Test
    void mudarRequisitosComCandidatosPedeConfirmacao() {
        long v = vagaPublicada();
        candidato(v, 4);

        assertThatThrownBy(() -> edicao.editar(v, editar((short) 5, null), empresa))
                .isInstanceOfSatisfying(AlteracoesCriticasException.class,
                        e -> assertThat(e.getCamposCriticos()).containsExactly("anoMinimo"));
    }

    @Test
    void requisitosMudamCandidaturaFicaNaoElegivelNoFim() {
        long v = vagaPublicada();
        long doTerceiro = candidato(v, 3);
        long doQuinto = candidato(v, 5);

        edicao.editar(v, editar((short) 5, true), empresa);
        em.flush();
        em.clear();

        assertThat(jdbc.queryForObject("select elegivel from candidatura where id = ?", Boolean.class, doTerceiro)).isFalse();
        assertThat(jdbc.queryForObject("select elegivel from candidatura where id = ?", Boolean.class, doQuinto)).isTrue();
        List<Long> ordem = candidaturas.daEmpresaPorCompatibilidade(empresaId(), v, null, PageRequest.of(0, 10))
                .map(Candidatura::getId).getContent();
        assertThat(ordem).containsExactly(doQuinto, doTerceiro);
        assertThat(jdbc.queryForObject("select count(*) from vaga_alteracao where vaga_id = ? and campo = 'anoMinimo'",
                Long.class, v)).isEqualTo(1);
    }
}
