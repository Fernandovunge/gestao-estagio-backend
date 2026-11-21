package com.insutec.gestao_estagios.apoio;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.test.context.DynamicPropertySource;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nenhum teste que arranque o Spring pode usar a base de desenvolvimento (gestao_estagios): o Flyway aplicaria
 * lá as migrações do ramo antes de ele ser junto (foi assim que a V22 lá entrou a 2026-11-20). Cada um tem de
 * apontar a sua própria base com {@link DynamicPropertySource} (ver {@link BaseTemporaria}).
 */
class TestesUsamBaseTemporariaTest {

    @Test
    void todosOsTestesSpringTemBasePropria() throws Exception {
        var procura = new ClassPathScanningCandidateComponentProvider(false);
        procura.addIncludeFilter(new AnnotationTypeFilter(SpringBootTest.class));

        List<String> semBase = procura.findCandidateComponents("com.insutec.gestao_estagios").stream()
                .map(b -> b.getBeanClassName())
                .filter(nome -> !temBasePropria(nome))
                .sorted()
                .toList();

        assertThat(semBase).as("testes @SpringBootTest sem @DynamicPropertySource para a base").isEmpty();
    }

    private static boolean temBasePropria(String nome) {
        try {
            for (Class<?> c = Class.forName(nome); c != null && c != Object.class; c = c.getSuperclass()) {
                if (Arrays.stream(c.getDeclaredMethods()).anyMatch(TestesUsamBaseTemporariaTest::defineBase)) {
                    return true;
                }
            }
            return false;
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(nome, e);
        }
    }

    private static boolean defineBase(Method m) {
        return m.isAnnotationPresent(DynamicPropertySource.class);
    }
}
