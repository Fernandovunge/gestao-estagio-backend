package com.insutec.gestao_estagios.painel.service;

import com.insutec.gestao_estagios.ia.servico.EstadoIaService;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.EnvioEmail;
import com.insutec.gestao_estagios.painel.dto.EmailFalhadoResponse;
import com.insutec.gestao_estagios.painel.dto.PainelAdminResponse;
import com.insutec.gestao_estagios.painel.dto.PainelAdminResponse.*;
import com.insutec.gestao_estagios.seguranca.bloqueio.ProtecaoLogin;
import com.insutec.gestao_estagios.falhas.FalhasService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Resumo do painel do ADMIN: uma consulta agregada por tabela. As séries de 7 dias usam os dias de
 * Luanda (6 dias atrás … hoje); a de 24 horas começa 24 h antes de agora.
 */
@Service
public class PainelAdminService {

    static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");
    public static final String FALHAS = "('LOGIN_SENHA_ERRADA','LOGIN_IDENTIFICADOR_DESCONHECIDO','LOGIN_CONTA_INDISPONIVEL','LOGIN_BLOQUEADO')";

    private final JdbcTemplate jdbc;
    private final ProtecaoLogin protecao;
    private final EnvioEmail envio;
    private final EstadoIaService ia;
    private final FalhasService falhas;
    private final Clock relogio;

    public PainelAdminService(JdbcTemplate jdbc, ProtecaoLogin protecao, EnvioEmail envio, EstadoIaService ia,
                              FalhasService falhas, Clock relogio) {
        this.jdbc = jdbc;
        this.falhas = falhas;
        this.protecao = protecao;
        this.envio = envio;
        this.ia = ia;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public PainelAdminResponse resumo() {
        Instant agora = Instant.now(relogio);
        LocalDate hoje = LocalDate.ofInstant(agora, LUANDA);
        return new PainelAdminResponse(empresas(hoje), contas(agora, hoje), acessos(agora, hoje), email(agora), ia.estado(),
                falhas.contarEmAberto());
    }

    private Empresas empresas(LocalDate hoje) {
        Map<String, Long> n = new HashMap<>();
        jdbc.query("""
                select case when estado_aprovacao = 'APROVADA' and conta_ativa then 'ATIVAS'
                            when estado_aprovacao = 'APROVADA' then 'DESATIVADAS'
                            else estado_aprovacao end, count(*)
                from empresa group by 1
                """, rs -> { n.put(rs.getString(1), rs.getLong(2)); });
        EmpresaEspera antiga = jdbc.query("""
                select id, nome, criado_em from empresa where estado_aprovacao = 'PENDENTE' order by criado_em, id limit 1
                """, (rs, i) -> new EmpresaEspera(rs.getLong(1), rs.getString(2), rs.getTimestamp(3).toInstant()))
                .stream().findFirst().orElse(null);
        // Aproximação: pendente no fim do dia = registada até lá e ainda não aprovada nesse momento.
        List<Long> serie = serieDiaria(hoje, """
                select count(*) from empresa e
                where e.criado_em < (d.dia + interval '1 day') at time zone 'Africa/Luanda'
                  and (e.estado_aprovacao = 'PENDENTE'
                       or (e.estado_aprovacao = 'APROVADA' and e.aprovada_em >= (d.dia + interval '1 day') at time zone 'Africa/Luanda'))
                """);
        return new Empresas(n.getOrDefault("PENDENTE", 0L), n.getOrDefault("ATIVAS", 0L), n.getOrDefault("DESATIVADAS", 0L),
                n.getOrDefault("REJEITADA", 0L), n.getOrDefault("EXTERNA", 0L), antiga, serie);
    }

    private Contas contas(Instant agora, LocalDate hoje) {
        Map<String, Long> porPapel = new TreeMap<>();
        jdbc.query("""
                select p.nome, count(*) from usuario u join usuario_papel up on up.usuario_id = u.id
                join papel p on p.id = up.papel_id where u.conta_ativa group by p.nome
                """, rs -> { porPapel.put(rs.getString(1), rs.getLong(2)); });
        long[] totais = jdbc.queryForObject("""
                select count(*) filter (where conta_ativa), count(*) filter (where not conta_ativa),
                       count(*) filter (where criado_em >= ?)
                from usuario
                """, (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2), rs.getLong(3)},
                Timestamp.from(agora.minus(Duration.ofDays(7))));
        long bloqueadas = protecao.bloqueiosEmCurso().stream().filter(b -> b.usuarioId() != null).count();
        // Aproximação: não há histórico de ativação; conta as contas ativas hoje criadas até ao fim de cada dia.
        List<Long> serie = serieDiaria(hoje, """
                select count(*) from usuario u
                where u.conta_ativa and u.criado_em < (d.dia + interval '1 day') at time zone 'Africa/Luanda'
                """);
        return new Contas(porPapel, totais[0], totais[1], bloqueadas, totais[2], porPapel.getOrDefault("ADMIN", 0L), serie);
    }

    private Acessos acessos(Instant agora, LocalDate hoje) {
        Instant desde24 = agora.minus(Duration.ofHours(24));
        long[] r = jdbc.queryForObject("""
                select count(*) filter (where evento in %s),
                       count(*) filter (where evento = 'BLOQUEIO_ATIVADO'),
                       count(*) filter (where evento = 'LIMITE_IP')
                from registo_acesso where criado_em > ? and criado_em <= ?
                """.formatted(FALHAS), (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2), rs.getLong(3)},
                Timestamp.from(desde24), Timestamp.from(agora));
        Long[] porHora = new Long[24];
        Arrays.fill(porHora, 0L);
        jdbc.query("""
                select floor(extract(epoch from (criado_em - ?)) / 3600)::int, count(*)
                from registo_acesso where evento in %s and criado_em > ? and criado_em <= ? group by 1
                """.formatted(FALHAS), rs -> {
            int h = Math.min(23, Math.max(0, rs.getInt(1)));
            porHora[h] += rs.getLong(2);
        }, Timestamp.from(desde24), Timestamp.from(desde24), Timestamp.from(agora));
        List<Long> porDia = serieDiaria(hoje, """
                select count(*) from registo_acesso r where r.evento in %s
                  and r.criado_em >= d.dia at time zone 'Africa/Luanda'
                  and r.criado_em < (d.dia + interval '1 day') at time zone 'Africa/Luanda'
                """.formatted(FALHAS));
        double media = porDia.stream().mapToLong(Long::longValue).sum() / 7.0;
        return new Acessos(r[0], r[1], r[2], media, List.of(porHora), porDia);
    }

    private Email email(Instant agora) {
        return jdbc.queryForObject("""
                select count(*) filter (where email_estado = 'ENVIADO' and criada_em >= ?),
                       count(*) filter (where email_estado = 'FALHOU' and criada_em >= ?),
                       count(*) filter (where email_estado = 'PENDENTE'),
                       max(criada_em) filter (where email_estado = 'ENVIADO')
                from notificacao
                """, (rs, i) -> new Email(envio.ligado(), rs.getLong(1), rs.getLong(2), rs.getLong(3),
                        rs.getTimestamp(4) == null ? null : rs.getTimestamp(4).toInstant()),
                Timestamp.from(agora.minus(Duration.ofDays(7))), Timestamp.from(agora.minus(Duration.ofDays(7))));
    }

    /** Os emails de aviso que falharam nos últimos 7 dias, mais recentes primeiro (até 50). */
    @Transactional(readOnly = true)
    public List<EmailFalhadoResponse> emailsFalhados() {
        Instant desde = Instant.now(relogio).minus(Duration.ofDays(7));
        return jdbc.query("""
                select n.id, u.email, n.tipo, n.titulo, n.criada_em, n.email_tentativas
                from notificacao n join usuario u on u.id = n.destinatario_id
                where n.email_estado = 'FALHOU' and n.criada_em >= ?
                order by n.criada_em desc, n.id desc limit 50
                """, (rs, i) -> new EmailFalhadoResponse(rs.getLong(1), rs.getString(2),
                TipoNotificacao.valueOf(rs.getString(3)), rs.getString(4), rs.getTimestamp(5).toInstant(),
                rs.getShort(6)), Timestamp.from(desde));
    }

    /**
     * Uma contagem por dia de Luanda (6 dias atrás … hoje). d.dia é um timestamp SEM fuso (meia-noite local),
     * convertido com "at time zone 'Africa/Luanda'": assim não depende do fuso da sessão nem do servidor.
     */
    private List<Long> serieDiaria(LocalDate hoje, String contagemDoDia) {
        List<Long> serie = new ArrayList<>(jdbc.queryForList("""
                select (%s) from generate_series(cast(?::date - 6 as timestamp), cast(?::date as timestamp),
                                                  interval '1 day') as d(dia) order by d.dia
                """.formatted(contagemDoDia), Long.class, Date.valueOf(hoje), Date.valueOf(hoje)));
        return List.copyOf(serie);
    }
}
