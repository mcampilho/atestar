# Atestar

App Android leve e sem publicidade com preços de combustíveis em Portugal: mapa, geolocalização e
os postos mais próximos, mais baratos e mais económicos (preço + custo da deslocação).

Versão em inglês: [README.md](README.md)

| Lista | Mapa | Detalhe do posto |
|---|---|---|
| ![Lista](docs/images/list-pt.png) | ![Mapa](docs/images/map-pt.png) | ![Detalhe](docs/images/detail-pt.png) |

## Funcionalidades
- Preços oficiais da DGEG (Direção-Geral de Energia e Geologia), guardados localmente (SQLite/Room)
  e atualizados ao abrir a app (no máximo 1x por hora). A data dos dados é sempre mostrada e a
  cache funciona sem rede.
- Ordenação por distância, preço ou **mais económico**: preço mais o combustível gasto na ida e volta,
  com o consumo do teu carro e os litros por atestado.
- Filtros: combustível (gasolina 95/98, gasóleo, GPL, GNC/GNL), marca, raio; descontos por marca.
- Mapa baseado em OpenStreetMap (sem chave Google): bolhas de preço com cores, toque para ver o cartão.
- Detalhe do posto: horário com "aberto agora" (feriados incluídos), serviços, meios de pagamento e
  navegação na tua app de mapas.
- Sem anúncios, sem conta, sem análises, sem servidor próprio. A localização só é usada no dispositivo.
- Línguas: inglês, português (Portugal), espanhol. Android 8.0+ (API 26).

## Dados e créditos
- Preços e postos: API pública da DGEG (`precoscombustiveis.dgeg.gov.pt`). A DGEG permite a reutilização
  livre desde que indique a DGEG como fonte e a data da última atualização (a app faz as duas coisas).
  Este projeto não é afiliado à DGEG. Os preços são comunicados pelos operadores: confirma sempre na bomba.
- Mapa: © contribuidores do OpenStreetMap, desenhado com [osmdroid](https://github.com/osmdroid/osmdroid)
  (Apache-2.0). Os mosaicos vêm dos servidores públicos do OpenStreetMap, pensados para uso leve.
- Ideias de interface: inspirada na app iOS PortuGAS; não foram copiados recursos nem textos.
- `docs/postos-sample.csv` é uma exportação de exemplo dos dados da DGEG, usada na análise.

## Versão web
Online: <https://mcampilho.github.io/atestar/> (funciona no computador em horizontal e no telemóvel em vertical; pode ser instalada como app).

`web/` é a mesma app em HTML/CSS/JavaScript simples (sem passo de compilação, sem servidor próprio):
chama a API da DGEG diretamente a partir do navegador (a API permite-o), guarda a cache e as definições no
navegador e funciona sem rede com os dados guardados. O ecrã adapta-se: num computador ou tablet em
horizontal a lista e o mapa ficam lado a lado (definições numa gaveta lateral); num telemóvel em vertical
há três separadores (Postos, Mapa, Definições). Inglês, português e espanhol, com os textos gerados a
partir do `strings.xml` do Android (`python3 web/tools/xml2i18n.py`). Pode ser instalada como app (PWA)
quando servida por https.

Para experimentar localmente (a localização funciona em `localhost`; noutros sítios precisa de https):
```
python3 -m http.server 8080 --directory web
```
e abrir <http://localhost:8080>. Testes (Node 22+, sem dependências): `node --test "tests/web/*.test.mjs"`.
Mapa: [Leaflet](https://leafletjs.com) (BSD-2-Clause, incluído em `web/vendor/leaflet`) com mosaicos do OpenStreetMap.

## Documentação
- [docs/design.md](docs/design.md) - desenho da interface (em inglês)
- [docs/architecture.md](docs/architecture.md) - camadas, cache, fórmula do "mais económico" (em inglês)

## Compilar e testar (Windows)
Precisa do JDK 21 e do Android SDK (`JAVA_HOME`, `ANDROID_HOME`; `src/local.properties` com `sdk.dir`).
```
cd src
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```
Os testes unitários ficam em `tests/` (ligados ao Gradle). O DAO Room ainda não tem teste no
dispositivo. A versão de lançamento (R8) tem cerca de 1,7 MB sem assinar; as chaves de assinatura não
fazem parte do repositório.

## Estrutura
- `src/` - projeto Gradle (Kotlin, Jetpack Compose)
- `web/` - versão web (HTML/CSS/JavaScript)
- `tests/` - testes (`unit`, `android`, `web`)
- `docs/` - design, arquitetura, imagens, amostra de dados
- `builds/` - saídas de compilação (ignorada pelo git)

## Licença
MIT, ver [LICENSE](LICENSE).
