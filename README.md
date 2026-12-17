# Lokal dokumentsökning

Java-CLI för att importera `.txt`- och `.md`-filer, söka i dem med MongoDB-textindex
eller lokala embeddings från Ollama och använda Redis för cache, sökhistorik och statistik.

## Krav och start

- Java 17 eller senare och Maven
- MongoDB och Redis lokalt
- Ollama lokalt med en embedding-modell installerad, till exempel `ollama pull bge-m3`

Inställningar läses från `.env` i aktuell katalog/föräldrakataloger eller nära
programmets JAR-fil; miljövariabler har företräde. Kopiera `.env.example` till `.env`
och ändra värdena för din miljö. Den personliga `.env`-filen ignoreras av Git; checka
inte in lösenord. MongoDB använder `MONGO_HOST`, `MONGO_PORT`,
`MONGO_USER`, `MONGO_PASSWORD` och `MONGO_DATABASE`. `MONGO_URI` kan anges som
alternativ till värd/port/inloggning och `MONGO_AUTH_SOURCE` styr auth-databasen
(standard `admin`). Redis använder `REDIS_HOST` och `REDIS_PORT`; Ollama använder
`OLLAMA_URL` och `EMBEDDING_MODEL`. `CACHE_TTL_SECONDS`, `CHUNK_MAX_WORDS`,
`CHUNK_OVERLAP_WORDS` och `VECTOR_MIN_SCORE` styr cachelivslängd, chunkning och minsta
cosinuspoäng. `.env`-värden skrivs inte ut av programmet.

Ange `DOTENV_PATH` om konfigurationsfilen finns på en annan plats. Om Java-programmet
kör på värddatorn med Docker-portar publicerade använder du vanligtvis `localhost`.
Om Java-programmet också körs i Docker, ange i stället MongoDB-, Redis- och
Ollama-servicenamnen från dess Docker-nätverk i `.env`.
På Windows PowerShell skapar du den lokala konfigurationen med
`Copy-Item .env.example .env`.

Bygg en körbar jar:

```text
mvn package
java -jar target/local-document-search-1.0.0.jar --help
```

## Kommandon

`help` visar kommandona i formatet `kommando <input> - "beskrivning"`:

```text
import <sökväg> - "Importera en fil eller alla .txt/.md-filer i en mapp."
search <fråga> [--mode fulltext|vector] [--limit antal] - "Sök i dokumenten."
history - "Visa de senaste sökningarna."
stats - "Visa import-, sök- och cache-statistik."
clear --yes - "Ta bort alla dokument och chunks ur MongoDB."
exit - "Avsluta det interaktiva läget."
```

Exempel på faktiska anrop:

```text
java -jar target/local-document-search-1.0.0.jar import C:\dokument
java -jar target/local-document-search-1.0.0.jar import C:\dokument\anteckning.md
java -jar target/local-document-search-1.0.0.jar search "projektplan"
java -jar target/local-document-search-1.0.0.jar search --mode vector "hur fungerar sökningen?"
java -jar target/local-document-search-1.0.0.jar search mode vector "hur fungerar sökningen?"
java -jar target/local-document-search-1.0.0.jar history
java -jar target/local-document-search-1.0.0.jar stats
java -jar target/local-document-search-1.0.0.jar clear --yes
```

Starta utan argument för ett interaktivt läge. Där kan du köra samma kommandon
upprepade gånger; avsluta med `exit` eller `quit`. Sökvägar och fraser med blanksteg
kan anges inom citationstecken.

Vid programstart verifieras att en SLF4J-provider är tillgänglig innan konfiguration
och kommandon laddas.

`clear --yes` tar bort samtliga MongoDB-dokument och chunks/vektorer. Utan `--yes`
visas en varning och inget raderas. Redis-historik och statistik lämnas kvar.

## Kodstruktur

- `org.example.docsearch.App` startar programmet och kopplar ihop CLI och tjänster.
- `org.example.docsearch.cli` innehåller kommandon, interaktiv terminal och startkontroller.
- `org.example.docsearch.document` hanterar filimport och chunkning.
- `org.example.docsearch.search` hanterar fulltext-/vektorsökning och sökträffar.
- `org.example.docsearch.infrastructure` innehåller MongoDB-/Redis-anslutningar,
  Ollama-klienten och hashning.
- `org.example.docsearch.config` läser och validerar inställningar.

Katalogimport går rekursivt och ignorerar andra filändelser. Tomma filer hoppas över.
En fil identifieras med sin kanoniska sökväg; samma SHA-256-innehåll på samma sökväg
indexeras inte igen. Ändrat innehåll ersätter filens gamla chunkar och vektorer.
MongoDB lagrar dokument, metadata, chunkar och vektorer. Redis är endast cache och
driftdata; sökresultatcache knyts till indexversionen så en ny import inte ger gamla träffar.

Fulltextsökningen använder MongoDBs textindex. Vektorsökningen hämtar query-embedding
från Ollama eller Redis och rankar MongoDB-chunkar med cosinuslikhet. Båda söklägena
cachar resultaten med TTL; CLI-utskriften anger om resultaten kom från Redis-cache eller
MongoDB. Resultatcache får TTL från `CACHE_TTL_SECONDS`. Sökhistoriken sparar högst
20 frågor i en Redis-lista och tar bort den äldsta när en ny fråga överskrider gränsen.
Historiklistans TTL sätts från `CACHE_TTL_SECONDS` och förnyas vid varje sökning.
Statistik- och indexversionsräknare har ingen TTL eftersom de används som beständig
driftstatistik.

## Chunkning

Chunkar byggs genom att gruppera hela meningar upp till `CHUNK_MAX_WORDS`
(standard 400 ord); `CHUNK_OVERLAP_WORDS` (standard 50) gör att meningar överlappar
mellan chunkar utan att delas. Gränserna följer `.env` och kräver ingen modellspecifik
tokenizer. En enskild avslutad mening som överskrider maxgränsen sparas som en hel,
större chunk. Löptext utan tydliga meningsgränser delas vid ordgräns. Sökresultatens
utdrag visar hela meningar, även om en lång mening gör utdraget längre än standardgränsen.
Kör `import` igen på befintliga filer efter uppdateringen så att deras chunkar byggs om
med meningsgränser.
`VECTOR_MIN_SCORE` filtrerar bort semantiska resultat under konfigurerad cosinuslikhet.
Embeddings skapas i Ollama i batchar om högst 32 chunkar.
