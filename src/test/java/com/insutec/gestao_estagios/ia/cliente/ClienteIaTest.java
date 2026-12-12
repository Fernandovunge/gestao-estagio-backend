package com.insutec.gestao_estagios.ia.cliente;

import com.insutec.gestao_estagios.ia.IaProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ClienteIaTest {

    private MockRestServiceServer servidor;
    private ClienteIa cliente;

    @BeforeEach
    void preparar() {
        IaProperties p = new IaProperties();
        p.setChave("segredo");
        RestClient.Builder builder = RestClient.builder().baseUrl(p.getUrl());
        servidor = MockRestServiceServer.bindTo(builder).build();
        RestClient rest = builder.build();
        cliente = new ClienteIa(p, rest, rest);
    }

    @Test
    void vetoresEnviaChaveELeResposta() {
        servidor.expect(requestTo("http://127.0.0.1:8001/v1/vetores"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Chave-Servico", "segredo"))
                .andRespond(withSuccess("{\"modelo\":\"m\",\"dimensao\":2,\"vetores\":[[0.6,0.8]]}",
                        MediaType.APPLICATION_JSON));

        RespostaVetores r = cliente.vetores(List.of("texto"));

        assertThat(r.modelo()).isEqualTo("m");
        assertThat(r.dimensao()).isEqualTo(2);
        assertThat(r.vetores().getFirst()).containsExactly(0.6f, 0.8f);
        servidor.verify();
    }

    @Test
    void erro500Indisponivel() {
        servidor.expect(requestTo("http://127.0.0.1:8001/v1/vetores")).andRespond(withServerError());
        assertThatThrownBy(() -> cliente.vetores(List.of("x"))).isInstanceOf(IaIndisponivelException.class);
    }

    @Test
    void erro422Rejeitado() {
        servidor.expect(requestTo("http://127.0.0.1:8001/v1/cv/texto"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"detail\":\"Não foi possível ler o PDF.\"}"));
        assertThatThrownBy(() -> cliente.textoCv(new byte[]{1}, "cv.pdf"))
                .isInstanceOfSatisfying(IaPedidoRejeitadoException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(422);
                    assertThat(e.getMessage()).contains("Não foi possível ler o PDF.");
                });
    }

    @Test
    void textoCvLeResposta() {
        servidor.expect(requestTo("http://127.0.0.1:8001/v1/cv/texto"))
                .andExpect(header("X-Chave-Servico", "segredo"))
                .andRespond(withSuccess("{\"texto\":\"Java\",\"paginas\":1,\"legivel\":true,"
                                + "\"pareceCv\":false,\"margem\":-0.02,\"sinais\":[\"email\"]}",
                        MediaType.APPLICATION_JSON));
        assertThat(cliente.textoCv(new byte[]{1}, "cv.pdf"))
                .isEqualTo(new RespostaCv("Java", 1, true, false, -0.02, List.of("email")));
    }

    @Test
    void saudeComErroDevolveVazio() {
        servidor.expect(requestTo("http://127.0.0.1:8001/v1/saude")).andRespond(withServerError());
        assertThat(cliente.saude()).isEmpty();
    }

    @Test
    void saudeOk() {
        servidor.expect(requestTo("http://127.0.0.1:8001/v1/saude"))
                .andRespond(withSuccess("{\"estado\":\"ok\",\"modelo\":\"m\",\"dimensao\":384,\"dispositivo\":\"cpu\"}",
                        MediaType.APPLICATION_JSON));
        assertThat(cliente.saude()).contains(new RespostaSaude("ok", "m", 384, "cpu"));
    }

    @Test
    void chaveErradaEServicoIndisponivelENaoCvIlegivel() {
        servidor.expect(requestTo("http://127.0.0.1:8001/v1/cv/texto"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"detail\":\"Chave de serviço inválida.\"}"));
        assertThatThrownBy(() -> cliente.textoCv(new byte[]{1}, "cv.pdf"))
                .isInstanceOf(IaIndisponivelException.class)
                .hasMessageContaining("401");
    }

    @Test
    void rotaInexistenteEServicoIndisponivel() {
        servidor.expect(requestTo("http://127.0.0.1:8001/v1/vetores")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> cliente.vetores(List.of("x"))).isInstanceOf(IaIndisponivelException.class);
    }
}
