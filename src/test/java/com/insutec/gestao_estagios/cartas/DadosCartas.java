package com.insutec.gestao_estagios.cartas;

import com.insutec.gestao_estagios.cartas.dto.CoordenadorCursoRequest;
import com.insutec.gestao_estagios.cartas.dto.PedidoCartaRequest;
import com.insutec.gestao_estagios.cartas.service.CoordenadorCursoService;
import com.insutec.gestao_estagios.cartas.service.PedidoCartaService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;

/** Um cenário de cartas numa instituição nova: coordenação, curso com coordenador (com assinatura), orientador e estudante. */
public class DadosCartas {

    private static final AtomicInteger SEQ = new AtomicInteger();

    public final JdbcTemplate jdbc;
    public final long inst, curso, orientador, estudante, coordenador;
    public final Authentication coordenacao, aluno, coord;

    public DadosCartas(JdbcTemplate jdbc, CoordenadorCursoService coordenadores) {
        this.jdbc = jdbc;
        int n = SEQ.incrementAndGet();
        inst = jdbc.queryForObject("insert into instituicao (nome, sigla) values (?, ?) returning id", Long.class,
                "Instituto Superior Politécnico " + n, "IS" + n);
        curso = curso("Engenharia Informática");
        jdbc.update("insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2026/2027', '2026-09-01', '2027-07-31', true)", inst);
        coordenacao = autenticacao(usuario("INSTITUICAO", "Coordenação"), "INSTITUICAO");
        orientador = usuario("ORIENTADOR", "Luís Almeida");
        jdbc.update("insert into orientador (usuario_id) values (?)", orientador);
        estudante = estudante(curso, "Ana Lemos");
        aluno = autenticacao(estudante, "ESTUDANTE");
        coordenador = coordenadores.criar(new CoordenadorCursoRequest("Rui Neto", "r" + SEQ.incrementAndGet() + "@dc.ao", "MSc.",
                "Coordenador dos Cursos das Engenharias", List.of(curso)), coordenacao).id();
        coord = autenticacao(coordenador, "COORDENADOR_CURSO");
        coordenadores.guardarAssinatura(new MockMultipartFile("ficheiro", "a.png", "image/png", CoordenadorCursoIntegracaoTest.PNG), coord);
    }

    public long curso(String nome) {
        return jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, ?) returning id", Long.class, inst, nome);
    }

    public long usuario(String papel, String nome) {
        long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada, alteracao_senha_obrigatoria,
                                     instituicao_id, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, now(), now()) returning id
                """, Long.class, nome, "d" + SEQ.incrementAndGet() + "@dc.ao", inst);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        return id;
    }

    public long estudante(long cursoId, String nome) {
        long id = usuario("ESTUDANTE", nome);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id, curso_id) values (?, ?, ?, ?)", id, "2022" + id, inst, cursoId);
        return id;
    }

    /** Um pedido do estudante já triado (PARA_ASSINATURA). */
    public long paraAssinar(PedidoCartaService pedidos, String entidade) {
        long id = pedidos.pedir(new PedidoCartaRequest(entidade, "Departamento de Tecnologias da Informação", null), aluno).id();
        pedidos.triar(id, orientador, coordenacao);
        return id;
    }
}
