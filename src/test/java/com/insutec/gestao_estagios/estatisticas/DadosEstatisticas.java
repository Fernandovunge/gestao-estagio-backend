package com.insutec.gestao_estagios.estatisticas;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

/** Dados de teste das estatísticas, escritos diretamente na base (sem passar pelas regras dos serviços). */
class DadosEstatisticas {

    private final JdbcTemplate jdbc;
    private final AtomicInteger seq = new AtomicInteger();

    DadosEstatisticas(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    static Timestamp t(String instante) {
        return Timestamp.from(Instant.parse(instante));
    }

    long insutec() {
        return jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
    }

    long instituicao(String nome) {
        return jdbc.queryForObject("insert into instituicao (nome, sigla) values (?, ?) returning id", Long.class, nome, nome);
    }

    long curso(long instituicao, String nome) {
        return jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, ?) returning id", Long.class, instituicao, nome);
    }

    long ano(long instituicao, String designacao, String inicio, String fim, boolean ativo) {
        return jdbc.queryForObject("""
                insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, ?, ?, ?, ?) returning id
                """, Long.class, instituicao, designacao, Date.valueOf(LocalDate.parse(inicio)), Date.valueOf(LocalDate.parse(fim)), ativo);
    }

    long usuario(String papel, Long instituicao) {
        int n = seq.incrementAndGet();
        Long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, now(), now()) returning id
                """, Long.class, "Pessoa " + n, "p" + n + "@x.ao", instituicao);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        return id;
    }

    long estudante(long instituicao, long curso) {
        long id = usuario("ESTUDANTE", instituicao);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id, curso_id) values (?, ?, ?, ?)",
                id, "N" + id, instituicao, curso);
        return id;
    }

    long empresa(String nome, String estado) {
        return jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em)
                values (?, ?, ?, ?, true, now(), now()) returning id
                """, Long.class, nome, "NIF-" + nome, "e" + seq.incrementAndGet() + "@x.ao", estado);
    }

    long vaga(long empresa) {
        return jdbc.queryForObject("""
                insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura, estado, numero_vagas)
                values (?, 'Vaga', 'Descrição', 'Informática', 'PRESENCIAL', '2027-06-30', 'PUBLICADA', 5) returning id
                """, Long.class, empresa);
    }

    long candidatura(long estudante, long vaga, String submetida, String estado) {
        return jdbc.queryForObject("""
                insert into candidatura (vaga_id, estudante_id, estado, submetida_em, atualizada_em)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, vaga, estudante, estado, t(submetida), t(submetida));
    }

    void historico(long candidatura, String estadoNovo, String quando) {
        jdbc.update("""
                insert into historico_candidatura (candidatura_id, estado_novo, origem, ocorrido_em) values (?, ?, 'EMPRESA', ?)
                """, candidatura, estadoNovo, t(quando));
    }

    long pedidoExterno(long estudante, String criado, String estado) {
        Long ficheiro = jdbc.queryForObject("""
                insert into ficheiro (nome_original, tipo_conteudo, tamanho_bytes, hash_sha256, caminho_relativo, dono_usuario_id)
                values ('c.pdf', 'application/pdf', 10, ?, ?, ?) returning id
                """, Long.class, "h" + seq.incrementAndGet(), "c/" + seq.get(), estudante);
        return jdbc.queryForObject("""
                insert into pedido_estagio_externo (estudante_id, empresa_nome, empresa_nif, empresa_contacto, data_inicio, data_fim,
                    modalidade, dias_trabalho, hora_entrada, hora_saida, comprovativo_ficheiro_id, estado, criado_em)
                values (?, 'Externa', '500', 'x@externa.ao', '2026-10-01', '2026-12-31', 'PRESENCIAL', 'MONDAY', '08:00', '16:00', ?, ?, ?)
                returning id
                """, Long.class, estudante, ficheiro, estado, t(criado));
    }

    /** Estágio normal (com candidatura e vaga). */
    long estagio(long estudante, long empresa, long vaga, long candidatura, String confirmado, String estado) {
        return jdbc.queryForObject("""
                insert into estagio (candidatura_id, estudante_id, vaga_id, empresa_id, estado, confirmado_em, criado_em, atualizado_em)
                values (?, ?, ?, ?, ?, ?, ?, ?) returning id
                """, Long.class, candidatura, estudante, vaga, empresa, estado, t(confirmado), t(confirmado), t(confirmado));
    }

    long estagioExterno(long estudante, long empresa, String confirmado, String estado) {
        return jdbc.queryForObject("""
                insert into estagio (estudante_id, empresa_id, externo, estado, confirmado_em, criado_em, atualizado_em)
                values (?, ?, true, ?, ?, ?, ?) returning id
                """, Long.class, estudante, empresa, estado, t(confirmado), t(confirmado), t(confirmado));
    }

    /** Estágio interno (spec 2026-11-23): sem candidatura, na empresa INTERNA da instituição. */
    long estagioInterno(long estudante, long empresaInterna, String confirmado, String estado) {
        return jdbc.queryForObject("""
                insert into estagio (estudante_id, empresa_id, interno, setor, estado, confirmado_em, criado_em, atualizado_em)
                values (?, ?, true, 'Departamento de Informática', ?, ?, ?, ?) returning id
                """, Long.class, estudante, empresaInterna, estado, t(confirmado), t(confirmado), t(confirmado));
    }

    /** Um estudante de `curso` com candidatura submetida em `submetida` e, se `confirmado` não for null, estágio. */
    long colocado(long instituicao, long curso, long empresa, String submetida, String confirmado, String estado) {
        long e = estudante(instituicao, curso);
        long v = vaga(empresa);
        long c = candidatura(e, v, submetida, confirmado == null ? "SUBMETIDA" : "CONFIRMADA");
        return confirmado == null ? 0 : estagio(e, empresa, v, c, confirmado, estado);
    }

    long avaliacao(long estagio, String estado, Double nota, String resultado, Double horas) {
        return jdbc.queryForObject("""
                insert into avaliacao (estagio_id, estado, nota_final, resultado, horas_validadas, criada_em) values (?, ?, ?, ?, ?, now())
                returning id
                """, Long.class, estagio, estado, nota, resultado, horas);
    }

    void registo(long estagio, String dia, String estado) {
        jdbc.update("""
                insert into registo_diario (estagio_id, data, estado, no_prazo, submetido_em) values (?, ?, ?, true, now())
                """, estagio, Date.valueOf(LocalDate.parse(dia)), estado);
    }

    void pedidoInterrupcao(long estagio, String origem, String estado, String criado) {
        jdbc.update("""
                insert into pedido_interrupcao (estagio_id, origem, motivo, estado, criado_em) values (?, ?, 'Motivo', ?, ?)
                """, estagio, origem, estado, t(criado));
    }
}
