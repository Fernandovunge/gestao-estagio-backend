package com.insutec.gestao_estagios.estudantes;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estudantes.controller.AreaInteresseController;
import com.insutec.gestao_estagios.estudantes.dto.AreaResumo;
import com.insutec.gestao_estagios.estudantes.dto.AtualizarPerfilRequest;
import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import com.insutec.gestao_estagios.estudantes.service.PerfilEstudanteService;
import com.insutec.gestao_estagios.ia.vetores.EstadoVetor;
import com.insutec.gestao_estagios.ia.vetores.RepositorioVetores;
import com.insutec.gestao_estagios.ia.vetores.TipoVetor;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Áreas de interesse do estudante (critério CC04 da compatibilidade, spec 2026-12-10). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class AreasInteresseIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_areas_interesse";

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
    @Autowired private PerfilEstudanteService perfil;
    @Autowired private AreaInteresseController controlador;
    @Autowired private RepositorioVetores vetores;
    @Autowired private Validator validador;

    private Authentication aluno;

    @BeforeEach
    void preparar() {
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values ('Ana', ?, 'hash', true, true, false, ?, now(), now()) returning id""", Long.class,
                "ai" + System.nanoTime() + "@x.ao", inst);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id) values (?, ?, ?)", id, "N" + id, inst);
        aluno = autenticacao(id, "ESTUDANTE");
    }

    private long area(String nome) {
        return jdbc.queryForObject("select id from area_interesse where nome = ?", Long.class, nome);
    }

    private static AtualizarPerfilRequest pedido(List<Long> areas) {
        return new AtualizarPerfilRequest("Gosto de redes e de resolver problemas.", "Luanda", null, null, null, List.of(), false, areas);
    }

    @Test
    void getAreasInteresseOrdenadas() {
        List<AreaResumo> areas = controlador.listar();
        assertThat(areas).hasSize(10);
        assertThat(areas).extracting(AreaResumo::nome).isSortedAccordingTo(String::compareTo);
    }

    @Test
    void perfilGravaAteTresAreas() {
        List<String> nomes = controlador.listar().stream().map(AreaResumo::nome).limit(3).toList();
        List<Long> ids = nomes.stream().map(this::area).toList();

        PerfilEstudanteResponse r = perfil.atualizarMeu(aluno, pedido(ids));

        assertThat(r.areasInteresse()).extracting(AreaResumo::nome).containsExactlyElementsOf(nomes);
        assertThat(perfil.obterMeu(aluno).areasInteresse()).hasSize(3);
        assertThat(vetores.estado(TipoVetor.INTERESSES, Long.valueOf(aluno.getName()))).contains(EstadoVetor.PENDENTE);
    }

    @Test
    void semAreasNoPedidoNaoMexe() {
        long a = controlador.listar().getFirst().id();
        perfil.atualizarMeu(aluno, pedido(List.of(a)));

        assertThat(perfil.atualizarMeu(aluno, pedido(null)).areasInteresse()).hasSize(1);
        assertThat(perfil.atualizarMeu(aluno, pedido(List.of())).areasInteresse()).isEmpty();
    }

    @Test
    void quatroAreasDa400() {
        List<Long> quatro = controlador.listar().stream().map(AreaResumo::id).limit(4).toList();
        assertThat(validador.validate(pedido(quatro))).extracting(ConstraintViolation::getMessage)
                .containsExactly("Escolha no máximo 3 áreas.");
    }

    @Test
    void areaInexistenteDa404() {
        assertThatThrownBy(() -> perfil.atualizarMeu(aluno, pedido(List.of(999_999L))))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Área de interesse não encontrada.");
    }
}
