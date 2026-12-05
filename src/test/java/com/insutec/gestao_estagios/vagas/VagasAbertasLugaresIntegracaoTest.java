package com.insutec.gestao_estagios.vagas;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.ia.vetores.RepositorioVetores;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import com.insutec.gestao_estagios.vagas.service.VagaService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** Uma vaga com os lugares todos ocupados (ofertas por responder e confirmações) ou fora do prazo não é oferecida aos estudantes. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class VagasAbertasLugaresIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_vagas_lugares";
    private static final AtomicInteger SEQ = new AtomicInteger();

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private VagaService vagas;
    @Autowired private RepositorioVetores vetores;
    @Autowired private JdbcTemplate jdbc;

    private long empresa, inst, quemVe;

    private long usuario(String papel) {
        int n = SEQ.incrementAndGet();
        long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada, alteracao_senha_obrigatoria,
                                     instituicao_id, criado_em, atualizado_em)
                values ('U', ?, 'hash', true, true, false, ?, now(), now()) returning id
                """, Long.class, "u" + n + "@lugares.ao", papel.equals("EMPRESA") ? null : inst);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        return id;
    }

    private long estudante() {
        long id = usuario("ESTUDANTE");
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id) values (?, ?, ?)", id, "L" + id, inst);
        return id;
    }

    private long vaga(String titulo, int lugares, LocalDate limite) {
        return jdbc.queryForObject("""
                insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura, estado,
                                  numero_vagas, data_publicacao, criado_em, atualizado_em)
                values (?, ?, 'Descrição', 'Informática', 'PRESENCIAL', ?, 'PUBLICADA', ?, now(), now(), now()) returning id
                """, Long.class, empresa, titulo, java.sql.Date.valueOf(limite), lugares);
    }

    private void candidatura(long vaga, String estado) {
        jdbc.update("insert into candidatura (vaga_id, estudante_id, estado) values (?, ?, ?)", vaga, estudante(), estado);
    }

    @BeforeEach
    void preparar() {
        jdbc.update("delete from candidatura");
        jdbc.update("delete from vaga");
        inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        int n = SEQ.incrementAndGet();
        empresa = jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, usuario_responsavel_id, criado_em, atualizado_em)
                values (?, ?, ?, 'APROVADA', true, ?, now(), now()) returning id
                """, Long.class, "Empresa " + n, "5400" + String.format("%06d", n), "e" + n + "@lugares.ao", usuario("EMPRESA"));
        quemVe = estudante();

        LocalDate prazo = RegrasVaga.hoje().plusDays(10);
        long livre = vaga("Com um lugar livre", 2, prazo);
        candidatura(livre, "APROVADA");
        candidatura(livre, "SUBMETIDA");
        long ofertas = vaga("Lugares com ofertas por responder", 2, prazo);
        candidatura(ofertas, "APROVADA");
        candidatura(ofertas, "CONFIRMADA");
        long recusada = vaga("Oferta recusada liberta o lugar", 1, prazo);
        candidatura(recusada, "RECUSADA");
        vaga("Prazo terminado", 1, RegrasVaga.hoje().minusDays(1));
    }

    @Test
    void listaSoComLugarLivreEDentroDoPrazo() {
        List<String> titulos = vagas.listarVagasPublicadas(PageRequest.of(0, 20)).map(VagaResponse::titulo).getContent();
        assertThat(titulos).containsExactlyInAnyOrder("Com um lugar livre", "Oferta recusada liberta o lugar");
    }

    @Test
    void recomendadasSoComLugarLivre() {
        List<String> titulos = vetores.vagasAbertasRecentes(quemVe, RegrasVaga.hoje(), 20).stream()
                .map(id -> jdbc.queryForObject("select titulo from vaga where id = ?", String.class, id)).toList();
        assertThat(titulos).containsExactlyInAnyOrder("Com um lugar livre", "Oferta recusada liberta o lugar");
    }
}
