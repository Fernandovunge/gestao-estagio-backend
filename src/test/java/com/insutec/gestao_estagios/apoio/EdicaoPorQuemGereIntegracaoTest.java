package com.insutec.gestao_estagios.apoio;

import com.insutec.gestao_estagios.empresas.dto.AtualizarEmpresaRequest;
import com.insutec.gestao_estagios.empresas.service.EmpresaService;
import com.insutec.gestao_estagios.estagios.DadosPlano;
import com.insutec.gestao_estagios.estudantes.dto.AtualizarEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.service.EstudanteService;
import com.insutec.gestao_estagios.orientadores.dto.EditarOrientadorRequest;
import com.insutec.gestao_estagios.orientadores.service.OrientadorService;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.supervisores.dto.EditarSupervisorRequest;
import com.insutec.gestao_estagios.supervisores.service.SupervisorService;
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

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import com.insutec.gestao_estagios.estudantes.entity.Turno;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Quem gere uma pessoa corrige os dados dela (spec 2026-11-21, ponto 3). */
@SpringBootTest
@Transactional
class EdicaoPorQuemGereIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_edicao_gestor";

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
    @Autowired private SupervisorService supervisores;
    @Autowired private OrientadorService orientadores;
    @Autowired private EstudanteService estudantes;
    @Autowired private EmpresaService empresas;
    @Autowired private Validator validador;
    @Autowired private tools.jackson.databind.ObjectMapper json;

    private DadosPlano dados;
    private DadosPlano outros;
    private Authentication coordenacao;

    @BeforeEach
    void preparar() {
        dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        outros = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        coordenacao = autenticacao(dados.usuario("Coordenação", inst), "INSTITUICAO");
    }

    private <T> String erro(T pedido) {
        return validador.validate(pedido).stream().map(ConstraintViolation::getMessage).findFirst().orElse(null);
    }

    // ---------- Supervisor (empresa) ----------

    @Test
    void empresaEditaOSeuSupervisor() {
        var r = supervisores.editar(dados.supervisor,
                new EditarSupervisorRequest("Maria Silva", "Chefe", "923 456 789", "TI", "Eng. Informática"), dados.comoEmpresa());

        assertThat(r.nomeCompleto()).isEqualTo("Maria Silva");
        assertThat(r.cargo()).isEqualTo("Chefe");
        assertThat(r.telefone()).isEqualTo("+244 923 456 789");
        assertThat(r.departamento()).isEqualTo("TI");
        assertThat(r.formacao()).isEqualTo("Eng. Informática");
    }

    @Test
    void outraEmpresaNaoEditaOSupervisor() {
        assertThatThrownBy(() -> supervisores.editar(dados.supervisor,
                new EditarSupervisorRequest("X Y", null, null, null, null), outros.comoEmpresa()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void telefoneInvalidoRecusado() {
        assertThat(erro(new EditarSupervisorRequest("Maria Silva", null, "12345", null, null)))
                .isEqualTo("O telefone deve ter 9 dígitos e começar por 9 ou 2 (pode ter +244).");
        assertThat(erro(new EditarSupervisorRequest("   ", null, null, null, null))).isNotNull();
    }

    // ---------- Orientador (coordenação) ----------

    @Test
    void coordenacaoEditaOOrientadorDaSuaInstituicao() {
        var r = orientadores.editar(dados.orientador,
                new EditarOrientadorRequest("Prof. João", "222 123 456", "Redes"), coordenacao);

        assertThat(r.nomeCompleto()).isEqualTo("Prof. João");
        assertThat(r.telefone()).isEqualTo("+244 222 123 456");
        assertThat(r.areaEspecialidade()).isEqualTo("Redes");
    }

    @Test
    void coordenacaoDeOutraInstituicaoNaoEditaOOrientador() {
        long outra = jdbc.queryForObject("""
                insert into instituicao (nome, sigla, criado_em, atualizado_em)
                values ('Outra', ?, now(), now()) returning id""", Long.class, "O" + System.nanoTime() % 100000);
        Authentication alheia = autenticacao(dados.usuario("Coord. alheia", outra), "INSTITUICAO");

        assertThatThrownBy(() -> orientadores.editar(dados.orientador,
                new EditarOrientadorRequest("X Y", null, null), alheia))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    // ---------- Estudante (coordenação) ----------

    private static AtualizarEstudanteRequest estudante(String bi, String turno) {
        return new AtualizarEstudanteRequest("Ana Silva", null, null, "923000111", bi, "EISI 4.º A",
                turno == null ? null : Turno.valueOf(turno),
                "Rosa Silva", "Mãe", "923000222");
    }

    @Test
    void coordenacaoAtualizaOsDadosNovosDoEstudante() {
        var r = estudantes.atualizarEstudante(dados.estudante, estudante("000000000la000", "POS_LABORAL"));

        assertThat(r.numeroBi()).isEqualTo("000000000LA000");
        assertThat(r.telefone()).isEqualTo("+244 923 000 111");
        assertThat(r.turma()).isEqualTo("EISI 4.º A");
        assertThat(r.turno()).isEqualTo("POS_LABORAL");
        assertThat(r.emergenciaNome()).isEqualTo("Rosa Silva");
        assertThat(r.emergenciaParentesco()).isEqualTo("Mãe");
        assertThat(r.emergenciaTelefone()).isEqualTo("+244 923 000 222");
        assertThat(r.numeroEstudante()).isEqualTo("N" + dados.estudante);
    }

    @Test
    void biRepetidoRecusado() {
        estudantes.atualizarEstudante(dados.estudante, estudante("000000000LA000", null));

        assertThatThrownBy(() -> estudantes.atualizarEstudante(outros.estudante, estudante("000000000LA000", null)))
                .isInstanceOf(RecursoDuplicadoException.class).hasMessage("Já existe um estudante com este n.º do BI.");
    }

    @Test
    void turnoEBiInvalidosRecusados() {
        assertThat(erro(estudante("123", null)))
                .isEqualTo("O n.º do BI deve ter 9 dígitos, 2 letras e 3 dígitos (ex.: 000000000LA000).");
        assertThatThrownBy(() -> json.readValue("{\"nomeCompleto\":\"Ana Silva\",\"turno\":\"NOITE\"}",
                AtualizarEstudanteRequest.class)).isInstanceOf(tools.jackson.core.JacksonException.class);
    }

    @Test
    void oEmailJaNaoMudaPelaFichaDoEstudante() {
        assertThatThrownBy(() -> json.readValue("{\"nomeCompleto\":\"Ana Silva\",\"email\":\"a@x.ao\"}",
                AtualizarEstudanteRequest.class))
                .isInstanceOf(tools.jackson.databind.exc.UnrecognizedPropertyException.class)
                .hasMessageContaining("email");
    }

    // ---------- Empresa (coordenação / ADMIN) ----------

    private static AtualizarEmpresaRequest empresa(String email, String website) {
        return new AtualizarEmpresaRequest("TechCorp", email, "222 333 444", "Rua 1, Luanda", "Luanda", "TI",
                "Software", "Rui Costa", "Diretor-geral", website);
    }

    @Test
    void empresaGanhaRepresentanteEWebsite() {
        var r = empresas.atualizarEmpresa(dados.empresaId, empresa("rh@tech.ao", "https://tech.ao"));

        assertThat(r.representanteNome()).isEqualTo("Rui Costa");
        assertThat(r.representanteCargo()).isEqualTo("Diretor-geral");
        assertThat(r.website()).isEqualTo("https://tech.ao");
        assertThat(r.localidade()).isEqualTo("Luanda");
        assertThat(r.telefone()).isEqualTo("+244 222 333 444");
        assertThat(erro(empresa("rh@tech.ao", "tech.ao"))).isEqualTo("O website deve começar por http:// ou https://.");
    }

    @Test
    void oEmailDeEntradaDeUmaEmpresaComContaNaoMudaPelaFicha() {
        String login = jdbc.queryForObject("select email from usuario where id = ?", String.class, dados.empresaUsuario);
        jdbc.update("update empresa set email_contacto = ? where id = ?", login, dados.empresaId);

        assertThatThrownBy(() -> empresas.atualizarEmpresa(dados.empresaId, empresa("novo@tech.ao", null)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O email de uma empresa com conta muda pelo pedido de alteração de email.");
    }

    @Test
    void desativarAEmpresaNaoAbreCaminhoParaMudarOEmailDeEntrada() {
        // Revisão final: desativar → mudar o email pela ficha → reativar mudava o login sem o link.
        String login = jdbc.queryForObject("select email from usuario where id = ?", String.class, dados.empresaUsuario);
        jdbc.update("update empresa set email_contacto = ?, conta_ativa = false where id = ?", login, dados.empresaId);
        jdbc.update("update usuario set conta_ativa = false where id = ?", dados.empresaUsuario);

        assertThatThrownBy(() -> empresas.atualizarEmpresa(dados.empresaId, empresa("desvio@tech.ao", null)))
                .isInstanceOf(RegraNegocioException.class);
        assertThat(jdbc.queryForObject("select email from usuario where id = ?", String.class, dados.empresaUsuario)).isEqualTo(login);
    }

    @Test
    void empresaExternaMudaOEmailDiretamente() {
        long externa = jdbc.queryForObject("select empresa_id from estagio where id = ?", Long.class, dados.externo);

        assertThat(empresas.atualizarEmpresa(externa, empresa("novo@externa.ao", null)).emailContacto())
                .isEqualTo("novo@externa.ao");
    }
}
