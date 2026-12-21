package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

/** Dados de teste dos relatórios da coordenação, escritos diretamente na base. Uma instância estática por classe de teste. */
public class DadosCoordenacao {

    private final JdbcTemplate jdbc;
    private final AtomicInteger seq = new AtomicInteger();

    DadosCoordenacao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    static Timestamp t(String instante) {
        return Timestamp.from(Instant.parse(instante));
    }

    static Date d(String dia) {
        return Date.valueOf(LocalDate.parse(dia));
    }

    /** Uma instituição nova (cada teste com a sua, para não se misturarem). */
    long instituicao() {
        int n = seq.incrementAndGet();
        return jdbc.queryForObject("insert into instituicao (nome, sigla) values (?, ?) returning id", Long.class, "Inst " + n, "I" + n);
    }

    long curso(long instituicao, String nome) {
        return jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, ?) returning id", Long.class, instituicao, nome);
    }

    long ano(long instituicao, String inicio, String fim) {
        return jdbc.queryForObject("""
                insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, ?, ?, ?, false) returning id
                """, Long.class, instituicao, "A" + seq.incrementAndGet(), d(inicio), d(fim));
    }

    void etapa(long ano, String tipo, String inicio, String fim) {
        jdbc.update("insert into etapa_ano_letivo (ano_letivo_id, tipo, inicio, fim) values (?, ?, ?, ?)", ano, tipo, d(inicio), d(fim));
    }

    long usuario(String papel, Long instituicao, String nome) {
        int n = seq.incrementAndGet();
        Long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, now(), now()) returning id
                """, Long.class, nome, "c" + n + "@x.ao", instituicao);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        return id;
    }

    /** {@code curso} nulo = estudante sem curso. O número é "N" + id. */
    long estudante(long instituicao, Long curso, String nome) {
        long id = usuario("ESTUDANTE", instituicao, nome);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id, curso_id) values (?, ?, ?, ?)",
                id, "N" + id, instituicao, curso);
        return id;
    }

    void desativar(long usuario) {
        jdbc.update("update usuario set conta_ativa = false where id = ?", usuario);
    }

    long orientador(long instituicao, String nome) {
        long id = usuario("ORIENTADOR", instituicao, nome);
        jdbc.update("insert into orientador (usuario_id) values (?)", id);
        return id;
    }

    long empresa(String nome) {
        long responsavel = usuario("EMPRESA", null, "Responsável " + nome);
        int n = seq.incrementAndGet();
        return jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, usuario_responsavel_id, criado_em, atualizado_em)
                values (?, ?, ?, 'APROVADA', true, ?, now(), now()) returning id
                """, Long.class, nome, "5417" + String.format("%06d", n), "e" + n + "@x.ao", responsavel);
    }

    long vaga(long empresa) {
        return jdbc.queryForObject("""
                insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura, estado,
                                  numero_vagas, data_publicacao, criado_em, atualizado_em)
                values (?, 'Vaga', 'Descrição', 'Informática', 'PRESENCIAL', '2027-06-30', 'PUBLICADA', 1, now(), now(), now()) returning id
                """, Long.class, empresa);
    }

    /** Vaga publicada em {@code publicada} com {@code lugares} lugares. */
    long vaga(long empresa, String publicada, int lugares, String estado) {
        return jdbc.queryForObject("""
                insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura, estado,
                                  numero_vagas, data_publicacao, criado_em, atualizado_em)
                values (?, 'Vaga', 'Descrição', 'Informática', 'PRESENCIAL', '2027-06-30', ?, ?, ?, now(), now()) returning id
                """, Long.class, empresa, estado, lugares, publicada == null ? null : t(publicada));
    }

    void alvo(long vaga, long curso) {
        jdbc.update("insert into vaga_curso_alvo (vaga_id, curso_id) values (?, ?)", vaga, curso);
    }

    void setor(long empresa, String setor, String estadoAprovacao) {
        jdbc.update("update empresa set setor_atividade = ?, estado_aprovacao = ? where id = ?", setor, estadoAprovacao, empresa);
    }

    long candidatura(long estudante, long vaga, String submetida, String estado) {
        return jdbc.queryForObject("""
                insert into candidatura (vaga_id, estudante_id, estado, submetida_em, atualizada_em)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, vaga, estudante, estado, t(submetida), t(submetida));
    }

    /** Estágio externo (sem candidatura) confirmado em {@code confirmado}. */
    long estagio(long estudante, long empresa, Long orientador, String estado, String inicio, String fim, String confirmado) {
        return jdbc.queryForObject("""
                insert into estagio (estudante_id, empresa_id, orientador_id, estado, data_inicio, data_fim, externo,
                                     confirmado_em, criado_em, atualizado_em)
                values (?, ?, ?, ?, ?, ?, true, ?, now(), now()) returning id
                """, Long.class, estudante, empresa, orientador, estado, d(inicio), d(fim), t(confirmado));
    }

    /** Passa o estágio a interno (no próprio INSTITUTO). */
    void interno(long estagio) {
        jdbc.update("update estagio set externo = false, interno = true where id = ?", estagio);
    }

    /** Plano do curso com módulos destas horas. */
    void planoCurso(long curso, String... horas) {
        long plano = jdbc.queryForObject("insert into plano_curso (curso_id, criado_em, atualizado_em) values (?, now(), now()) returning id",
                Long.class, curso);
        for (int i = 0; i < horas.length; i++) {
            jdbc.update("insert into plano_curso_modulo (plano_id, ordem, nome, horas) values (?, ?, ?, ?::numeric)", plano, i, "M" + i, horas[i]);
        }
    }

    void registo(long estagio, String dia, String horas, String estado) {
        jdbc.update("""
                insert into registo_diario (estagio_id, data, horas, estado, no_prazo, submetido_em)
                values (?, ?, ?::numeric, ?, true, now())
                """, estagio, d(dia), horas, estado);
    }

    long avaliacao(long estagio, String estado, String nota, String resultado, String horas) {
        return jdbc.queryForObject("""
                insert into avaliacao (estagio_id, estado, nota_final, resultado, horas_validadas, criada_em)
                values (?, ?, ?::numeric, ?, ?::numeric, now()) returning id
                """, Long.class, estagio, estado, nota, resultado, horas);
    }

    /** Ficha submetida com o resultado (1–5). */
    void ficha(long avaliacao, String resultado) {
        jdbc.update("insert into ficha_empresa (avaliacao_id, resultado, submetida_em, atualizada_em) values (?, ?::numeric, now(), now())",
                avaliacao, resultado);
    }

    void criterios(long avaliacao, int... notas) {
        for (int i = 0; i < notas.length; i++) {
            jdbc.update("insert into classificacao_criterio (avaliacao_id, criterio, nota) values (?, ?, ?)",
                    avaliacao, String.valueOf((char) ('A' + i)), notas[i]);
        }
    }

    long ficheiro(long dono) {
        return jdbc.queryForObject("""
                insert into ficheiro (nome_original, tipo_conteudo, tamanho_bytes, hash_sha256, caminho_relativo, dono_usuario_id)
                values ('f.pdf', 'application/pdf', 1, ?, ?, ?) returning id
                """, Long.class, "h" + seq.incrementAndGet(), "x/f" + seq.get() + ".pdf", dono);
    }

    void pedidoExterno(long estudante, String estado, String criado) {
        jdbc.update("""
                insert into pedido_estagio_externo (estudante_id, empresa_nome, empresa_nif, empresa_contacto, data_inicio, data_fim,
                    modalidade, dias_trabalho, hora_entrada, hora_saida, pausa_minutos, comprovativo_ficheiro_id, estado, criado_em)
                values (?, 'Externa', '999', 'x@x.ao', '2027-02-01', '2027-05-01', 'PRESENCIAL', 'MONDAY', '08:00', '16:00', 0, ?, ?, ?)
                """, estudante, ficheiro(estudante), estado, t(criado));
    }

    long tipoDocumento(long instituicao) {
        return jdbc.queryForObject("insert into tipo_documento (instituicao_id, nome, obrigatorio) values (?, ?, true) returning id",
                Long.class, instituicao, "BI " + seq.incrementAndGet());
    }

    long tipoDocumento(long instituicao, String nome, boolean obrigatorio, boolean ativo) {
        return jdbc.queryForObject("insert into tipo_documento (instituicao_id, nome, obrigatorio, ativo) values (?, ?, ?, ?) returning id",
                Long.class, instituicao, nome, obrigatorio, ativo);
    }

    void plano(long estagio, boolean formalizado) {
        jdbc.update("insert into plano_estagio (estagio_id, formalizado_em) values (?, ?)", estagio, formalizado ? t("2026-10-25T10:00:00Z") : null);
    }

    void relatorioFinal(long avaliacao, long dono, boolean devolvido) {
        jdbc.update("""
                insert into relatorio_estagio (avaliacao_id, tipo, ficheiro_id, entregue_em, no_prazo, devolvido_em)
                values (?, 'FINAL', ?, now(), true, ?)
                """, avaliacao, ficheiro(dono), devolvido ? t("2027-02-01T10:00:00Z") : null);
    }

    void documento(long estudante, long tipo, String estado, String submetido) {
        jdbc.update("""
                insert into documento_estudante (estudante_id, tipo_documento_id, ficheiro_id, estado, submetido_em)
                values (?, ?, ?, ?, ?)
                """, estudante, tipo, ficheiro(estudante), estado, t(submetido));
    }

    /** Evento do histórico do estágio (CONCLUIDO, INTERROMPIDO…) no instante dado. */
    void historico(long estagio, String evento, String instante) {
        jdbc.update("insert into estagio_historico (estagio_id, evento, origem, criado_em) values (?, ?, 'SISTEMA', ?)",
                estagio, evento, t(instante));
    }

    void inicioEfetivo(long estagio, String dia) {
        jdbc.update("update estagio set inicio_efetivo = ? where id = ?", d(dia), estagio);
    }

    void interrompidoEm(long estagio, String dia) {
        jdbc.update("update estagio set interrompido_em = ? where id = ?", d(dia), estagio);
    }

    void pedidoInterrupcao(long estagio, String estado, String criado) {
        jdbc.update("""
                insert into pedido_interrupcao (estagio_id, origem, motivo, estado, criado_em) values (?, 'ESTUDANTE', 'Motivo', ?, ?)
                """, estagio, estado, t(criado));
    }

    /** Relatório final entregue em {@code entregue}. */
    void relatorioFinal(long avaliacao, long dono, String entregue) {
        jdbc.update("""
                insert into relatorio_estagio (avaliacao_id, tipo, ficheiro_id, entregue_em, no_prazo) values (?, 'FINAL', ?, ?, true)
                """, avaliacao, ficheiro(dono), t(entregue));
    }

    void fechadaEm(long avaliacao, String instante) {
        jdbc.update("update avaliacao set fechada_em = ? where id = ?", t(instante), avaliacao);
    }

    void registoSubmetido(long estagio, String dia) {
        registo(estagio, dia, "8", "SUBMETIDO");
    }

    void atividade(long estagio, String prazo, String estado) {
        jdbc.update("""
                insert into atividade (estagio_id, ordem, titulo, prazo, estado, criada_em) values (?, 1, 'Atividade', ?, ?, now())
                """, estagio, d(prazo), estado);
    }

    void atualizada(long candidatura, String instante) {
        jdbc.update("update candidatura set atualizada_em = ? where id = ?", t(instante), candidatura);
    }

    void departamento(long orientador, String departamento) {
        jdbc.update("update orientador set departamento = ? where usuario_id = ?", departamento, orientador);
    }

    void horarioConfirmado(long estagio, boolean confirmado) {
        jdbc.update("update estagio set horario_confirmado_em = ? where id = ?", confirmado ? t("2026-11-01T10:00:00Z") : null, estagio);
    }

    /** Âmbito do ano {@code ano} da instituição, emitido a 4 dez. 2026. */
    public static Ambito ambito(long instituicao, long ano, String inicio, String fim, String fimCandidaturas, Long curso, String nomeCurso) {
        return new Ambito(instituicao, ano, "2026/2027", LocalDate.parse(inicio), LocalDate.parse(fim),
                fimCandidaturas == null ? null : LocalDate.parse(fimCandidaturas), curso, nomeCurso, "Marta Coordenadora",
                Formatos.inicio(LocalDate.parse("2026-12-04")).plusSeconds(3600 * 10));
    }
}
