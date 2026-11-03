# 0021 · SociosClient real: el fake se mantiene

Propone: Trinidad Sivoff (A) · Fecha: 03/11/2026 · Estado: propuesta (se acepta con el MR del SociosClient real; B y D revisan) · Modifica: 0005, punto 6 y Consecuencias (solo para SociosClient)

## Contexto

La decisión 0005 (punto 6 y Consecuencias) dice que A le pone `@Profile("!fake")` a su `SociosClient` real y borra `FakeSociosClient` en el mismo MR. El equipo ya hizo una excepción para `EquipamientoClient` (decisión 0006, punto 7) y para `NocheConsultas` y `NochePublicaService` (decisión 0019, punto 2): el fake se quedó. Con el `SociosClient` real queda sin definir si esa excepción vale también para socios.

Hoy nueve clases de test arrancan con el perfil `fake`, donde `SociosClient` es `FakeSociosClient` salvo que lo reemplacen con un mock:
- de D: `PerfilFakeTest`, `ReservaCancelacionConFakeTest`, `ReservaServiceTransaccionTest` y `ReevaluacionTransaccionTest`;
- de B: `CierreSesionPersistenciaTest`, `CierreFlujoTest`, `CierreAutomaticoTest`, `EventoEquipoFlujoTest` y `ReasignacionPersistenciaTest`.

## Decisión

1. **`@Profile("!fake")` en la real, y el fake se queda.**
   - `SociosHttp` y `SociosClientImpl` llevan `@Profile("!fake")`.
   - `FakeSociosClient` sigue con `@Profile("fake")`, y `FakeSociosClientTest` también se queda.
   - Nunca hay dos beans para `SociosClient`. Lo comprueban `ArranqueTest`, que sin el perfil exige un solo `SociosClientImpl`, y `PerfilFakeTest`.
2. **Modifica la 0005** (punto 6 y Consecuencias) solo para `SociosClient`, como la 0019 lo hizo para las dos interfaces de noches. La 0005 lleva una nota que lo indica.

## Alternativas

- **Borrar el fake, como dice la 0005:** las nueve clases de arriba, que son de D y de B, tendrían que simular ms-socios o cambiar de perfil.
- **Sin `@Profile` en la real, como `ReservaConsultas` (decisión 0008, punto 2):** con el perfil `fake` habría dos beans de `SociosClient`. Además, la real necesita ms-socios y Keycloak.

## Consecuencias

- **D y B:** con el perfil `fake` siguen recibiendo `FakeSociosClient`, y sin él, la real. Ningún test suyo cambia por esta decisión.
- **A:** si cambian los datos de ms-socios que usa el fake (los socios de la sección 2.8 del plan o los cupos de A.7), actualiza también `FakeSociosClient`, para que los dos respondan lo mismo.
- **Cuándo se borra el fake:** esta decisión no lo fija, igual que la 0019.
- En el grafo del plan 1 no hay flechas nuevas.
