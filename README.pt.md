# Atestar

App Android leve e sem publicidade com preços de combustíveis ao vivo para Portugal: mapa,
geolocalização e os postos mais próximos, mais baratos e mais económicos (preço + custo da
deslocação).

> Estado: planeamento (fase 1). Ainda sem código da app. Ver [docs/design.md](docs/design.md) e
> [docs/architecture.md](docs/architecture.md) (em inglês).

Versão em inglês: [README.md](README.md)

## Objetivos
- Só Android, Kotlin + Jetpack Compose, sem publicidade, sem conta, sem servidor próprio.
- Preços oficiais da DGEG (Direção-Geral de Energia e Geologia), guardados localmente
  (SQLite/Room) e atualizados ao abrir a app (no máximo 1x por hora); a data dos dados é
  sempre mostrada.
- Mapa baseado em OpenStreetMap (sem chave Google).
- Ordenação por distância, preço ou "mais económico" (preço + custo da deslocação, com o
  consumo do carro e os litros por atestado).
- Filtros: combustível, marca, raio. Línguas: en, pt, es.

## Fonte de dados
API pública da DGEG (`precoscombustiveis.dgeg.gov.pt`), com `docs/postos-sample.csv` como
exportação de exemplo. A DGEG exige indicar a DGEG como fonte e a data da última atualização.

## Estrutura
- `src/` - código da app (projeto Gradle, a criar)
- `tests/` - testes
- `docs/` - design, arquitetura, imagens, amostra de dados
- `builds/` - saídas de compilação (ignorada pelo git)

## Licença
MIT (a adicionar na primeira publicação).

## Compilar e testar (Windows)
Precisa do JDK 21 e do Android SDK (`JAVA_HOME`, `ANDROID_HOME`; `src/local.properties` tem `sdk.dir`).
```
cd src
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```
Os testes unitários ficam em `tests/` (ligados ao Gradle). Estado: domínio (modelos, Haversine, ranking), cliente DGEG, textos en/pt/es, cache
Room e repositório (refresh no máximo 1x/hora, troca atómica) feitos; o DAO Room ainda precisa de
teste no dispositivo. Os ecrãs Postos e Definições (combustível, ordenação, raio, marcas, carro, descontos, local;
en/pt/es) funcionam no emulador (capturas em `docs/images/`). O separador de mapa OpenStreetMap (bolhas de preço com cores, toque para ver o cartão) e a folha de
detalhe do posto (horário com "aberto agora", serviços, pagamentos, navegar) também já funcionam.
Feitos ainda: ícone, ligação à definição de língua por app (Android 13+) e build de lançamento com R8
testada (cerca de 1,7 MB sem assinar). A app chama-se **Atestar** (a pasta do repositório continua `bomba`).




