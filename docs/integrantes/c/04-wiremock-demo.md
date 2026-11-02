# WireMock del perfil demo

El compose combinado agrega el servicio `wiremock` a la red privada `club-net` y apunta allí las llamadas externas de `ms-observaciones`. No publica otro puerto en la computadora. Los datos se seleccionan cambiando las URLs base `DEMO_HORIZONS_URL` y `DEMO_OPENMETEO_URL`; las rutas disponibles son `/horizons/despejado`, `/horizons/bajo`, `/horizons/sin-soe`, `/open-meteo/despejado`, `/open-meteo/nublado` y `/open-meteo/fuera-de-alcance`; sus fixtures están en `infra/wiremock/`.

Para elegir otro escenario en PowerShell, por ejemplo una respuesta de Horizons sin `$$SOE` y clima nublado:

```powershell
$env:DEMO_HORIZONS_URL = 'http://wiremock:8080/horizons/sin-soe'
$env:DEMO_OPENMETEO_URL = 'http://wiremock:8080/open-meteo/nublado'
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --build
```

Los fixtures reproducen la muestra técnica del **20/10/2026 a las 08:30–09:00 UTC**; sirven para probar el transporte y el parseo en ese rango. No simulan efemérides dinámicas para cualquier fecha. La llamada real a JPL/Open-Meteo y un recorrido integral con horarios actuales se verifican cuando se preparen datos demo compatibles.
