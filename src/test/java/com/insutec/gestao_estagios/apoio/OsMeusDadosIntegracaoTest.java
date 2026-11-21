package com.insutec.gestao_estagios.apoio;

import com.insutec.gestao_estagios.empresas.dto.MinhaEmpresaRequest;
import com.insutec.gestao_estagios.empresas.service.EmpresaService;
import com.insutec.gestao_estagios.estagios.DadosPlano;
import com.insutec.gestao_estagios.identity.dto.MeusDadosRequest;
import com.insutec.gestao_estagios.identity.service.MeusDadosService;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Cada conta mantém os seus dados não críticos; a empresa a sua ficha (spec 2026-11-21). */
@SpringBootTest
@Transactional
class OsMeusDadosIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_meus_dados";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
        registo.add("app.bootstrap-admin.nome", () -> "");
        registo.add("app.bootstrap-admin.email", () -> "");
        registo.add("app.bootstrap-admin.senha", () -> "");
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private MeusDadosService meus;
    @Autowired private EmpresaService empresas;
    @Autowired private tools.jackson.databind.ObjectMapper json;

    private DadosPlano dados;

    @BeforeEach
    void preparar() {
        dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
    }

    @Test
    void supervisorGravaTelefoneEFormacao() {
        meus.gravar(new MeusDadosRequest("923 111 222", "Eng. Informática", null, null, null), dados.comoSupervisor());

        var r = meus.obter(dados.comoSupervisor());
        assertThat(r.papel()).isEqualTo("SUPERVISOR");
        assertThat(r.telefone()).isEqualTo("+244 923 111 222");
        assertThat(r.formacao()).isEqualTo("Eng. Informática");
        assertThat(r.emergenciaNome()).isNull();
    }

    @Test
    void estudanteGravaOContactoDeEmergencia() {
        var r = meus.gravar(new MeusDadosRequest("923 111 333", null, "Rosa Silva", "Mãe", "923 111 444"), dados.comoEstudante());

        assertThat(r.papel()).isEqualTo("ESTUDANTE");
        assertThat(r.emergenciaNome()).isEqualTo("Rosa Silva");
        assertThat(r.emergenciaParentesco()).isEqualTo("Mãe");
        assertThat(r.emergenciaTelefone()).isEqualTo("+244 923 111 444");
        assertThat(r.formacao()).isNull();
    }

    @Test
    void campoDeOutroPapelRecusado() {
        assertThatThrownBy(() -> meus.gravar(new MeusDadosRequest(null, "x", null, null, null), dados.comoOrientador()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Este campo não se aplica à sua conta.");
        assertThatThrownBy(() -> meus.gravar(new MeusDadosRequest(null, null, "Rosa Silva", null, null), dados.comoSupervisor()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Este campo não se aplica à sua conta.");
    }

    @Test
    void camposCriticosNaoExistemNestaRota() {
        for (String campo : new String[]{"nomeCompleto", "email", "numeroBi", "turma", "departamento"}) {
            assertThatThrownBy(() -> json.readValue("{\"" + campo + "\":\"x\"}", MeusDadosRequest.class))
                    .as(campo).isInstanceOf(UnrecognizedPropertyException.class).hasMessageContaining(campo);
        }
    }

    @Test
    void empresaEditaASuaFicha() {
        var r = empresas.editarMinha(new MinhaEmpresaRequest("222 333 444", "Rua 1", "Luanda, Talatona", "https://tech.ao",
                "Rui Costa", "Diretor-geral", "TI", "Software"), dados.comoEmpresa());

        assertThat(r.telefone()).isEqualTo("+244 222 333 444");
        assertThat(r.endereco()).isEqualTo("Rua 1");
        assertThat(r.localidade()).isEqualTo("Luanda, Talatona");
        assertThat(r.website()).isEqualTo("https://tech.ao");
        assertThat(r.representanteNome()).isEqualTo("Rui Costa");
        assertThat(empresas.minha(dados.comoEmpresa()).nome()).isEqualTo("TechCorp");
    }

    @Test
    void empresaNaoMudaNifNemNome() {
        for (String campo : new String[]{"nif", "nome", "emailContacto"}) {
            assertThatThrownBy(() -> json.readValue("{\"" + campo + "\":\"x\"}", MinhaEmpresaRequest.class))
                    .as(campo).isInstanceOf(UnrecognizedPropertyException.class);
        }
    }
}
