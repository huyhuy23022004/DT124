# DT124 - Phân tích email phishing ngoại tuyến từ tệp EML

Java 21 / Maven CLI that **reproduces the data schema and RQ1-RQ4 findings** of:

> Sharad Agarwal, Marie Vasek (2026). *Examining newly registered phishing domains at scale.*
> Journal of Cybersecurity, Vol. 12, Issue 1. DOI: `10.1093/cybsec/tyag020`

and extends it into a final-project prototype with:

- 45-feature expanded schema (legacy 30 features preserved)
- typosquatting / punycode-IDN detection and a Google Safe Browsing subdomain blind-spot risk
- lightweight English + Vietnamese social-engineering NLP
- tuned hybrid RandomForest + rule model (`Proposed v2`)
- real-corpus streaming (Enron `.tar.gz`, Phishing Pot `.zip`) without extraction
- statistical significance tests, ablation, cost, error analysis, charts, and a paper-mapping table
- an air-gapped Docker image and PowerShell helper scripts

The entire pipeline is **100% offline and zero-execution**: `.eml` files are parsed from an
InputStream, URLs are never fetched, and attachments are only inspected in RAM (never written
to disk or executed). There is **no GUI**.

## Prerequisites

- JDK 21 (Temurin 21 recommended)
- No Maven install required - the **Maven Wrapper** (`mvnw.cmd`) is bundled.
- Optional: Docker Desktop for the air-gapped run.

## Build & Test

```powershell
.\mvnw.cmd clean test        # compile and run the JUnit 5 suite
.\mvnw.cmd package -DskipTests
# produces target/dt124-cli-tool.jar (shaded, runnable)
java -jar target/dt124-cli-tool.jar --help
```

## CLI

```powershell
# Show usage
.\mvnw.cmd -q compile exec:java "-Dexec.args=--help"

# Scan one message (JSON report, optional PII anonymization)
.\mvnw.cmd -q compile exec:java "-Dexec.args=scan-file --input data/samples/phishing/phishing_0001.eml --out artifacts/final_report/scan_file.json --anonymize"

# Scan a directory (CSV summary)
.\mvnw.cmd -q compile exec:java "-Dexec.args=scan-dir --input data/samples --out artifacts/final_report/scan_dir.csv --anonymize"

# Reproduce paper RQ1-RQ4 on synthetic data
.\mvnw.cmd -q compile exec:java "-Dexec.args=reproduce --mode synthetic --out artifacts/final_report/reproduce_synthetic"

# Full synthetic benchmark (model comparison, ablation, alpha, stats, errors, charts)
.\mvnw.cmd -q compile exec:java "-Dexec.args=benchmark --mode synthetic --out artifacts/final_report/synthetic"

# Real benchmark, default caps 2000 benign + 2000 phishing
.\mvnw.cmd -q compile exec:java "-Dexec.args=benchmark --mode real --max-benign 2000 --max-phishing 2000 --out artifacts/final_report/real"

# Real benchmark on all archive messages (slow, high memory)
.\mvnw.cmd -q compile exec:java "-Dexec.args=benchmark --mode real --full --out artifacts/final_report/real_full"
```

`--mode all` runs synthetic first, then real (when the archives are present). `demo` is a
shortcut for the synthetic v2 benchmark. Both scan commands load
`artifacts/models/proposed_v2_synthetic.model` by default. Use `--model <file.model>`
to select another existing bundle, such as `artifacts/models/proposed_v2_real.model`.
A missing or invalid bundle causes the scan to exit with an error. The scan threshold
is 0.50, inclusive. A threshold reported by a benchmark applies to that evaluation.
Use bundles built from the same feature-extraction code. Older bundles can share the
45-column schema while assigning different values to `yara_hidden_login_form` and
`yara_total_hits` for a message.

Each completed benchmark track writes `parser_coverage.json` in its report directory.
Its run ID also appears in the terminal and `dataset_manifest.json`. Coverage uses the
number of files parsed successfully divided by the number of files accepted for
parsing, before deduplication. The JSON includes both file and record counts, and an
empty denominator gives a null coverage value. Use a fresh report directory per run
to retain old results. Benchmark bundles still go to the configured `modelDir`
under the project root, regardless of `--out`.

## Real corpora

Place the archives at:

```
data/raw/enron_mail_20150507.tar.gz   # CMU Enron, maildir/... entries
data/raw/phishing_pot.zip             # Phishing Pot, phishing_pot-main/email/*.eml
```

They are read **in place** with `GzipCompressorInputStream + TarArchiveInputStream` and
`ZipInputStream`; no archive is extracted. Each message is capped at 5 MB in RAM. The loader
accepts extension-less Enron maildir files and only `.eml` files under `/email/` from
Phishing Pot. Default caps are 2000 benign / 2000 phishing; `--full` disables them.

Record provenance and SHA-256 hashes with:

```powershell
.\scripts\prepare_real_data.ps1
```

Phishing Pot is licensed **CC BY-NC 4.0**; it is used here for non-commercial research.
Every Phishing Pot message is treated as phishing, which introduces label noise. See
`data/manifests/dataset_manifest.json` after running the script.

### Important real-data caveat

The real benchmark compares **Enron (1999-2002)** benign mail with **modern Phishing Pot**
phishing mail. Even after excluding `Year` and normalizing authentication fields, these two
sources differ in era, headers, language, and URL usage. A near-perfect real-data score
therefore measures **source/era separability**, not deployment performance. The group-disjoint
split is still reported, but a fair deployment estimate needs a same-era benign corpus. This
limitation is stated in the generated report and should be stated in the presentation.

## Docker (air-gapped)

```powershell
docker build -t dt124-cli .
docker run --rm --network=none `
  -v "${PWD}/data/raw:/app/data/raw:ro" `
  -v "${PWD}/artifacts:/app/artifacts" `
  dt124-cli benchmark --mode real --max-benign 2000 --max-phishing 2000 `
  --out /app/artifacts/final_report/real
```

Or run `.\scripts\run_offline_sandbox.ps1`. The runtime image is
`eclipse-temurin:21-jre-alpine` with `fontconfig` and `ttf-dejavu` for headless PNG charts;
the entrypoint sets `-Djava.awt.headless=true`. The container has no network at run time.

## Project layout

```
pom.xml                         Maven build (Jakarta Mail, jsoup, commons-csv, Jackson, Weka, JUnit 5)
Dockerfile / .dockerignore      Multi-stage build + air-gapped runtime image
scripts/                        prepare_real_data.ps1, run_offline_sandbox.ps1, build_slides.py
configs/experiment_config.json  seeds, folds, counts, real paths, alpha grid
rules/safe_indicators.yar       YARA-style safe indicator rules
data/samples/                   generated .eml corpus (benign & phishing)
data/raw/                       real archives (gitignored)
data/manifests/                 SHA-256 data manifest + provenance
artifacts/models/               committed ModelBundle (.model + .json sidecar)
artifacts/final_report/         committed real/ and synthetic/ tables, CSV, JSON, PNG charts
assets/paper/                   exact paper evidence crops rendered from tyag020.pdf
src/main/java/com/dt124/
  cli/        CliMain, CliArgs, ScanFile/ScanDir/Reproduce/Benchmark commands, ExplainService
  config/     AppConfig
  model/      ParsedEmail, EmailFeatureRecord, AuthResult, AttachmentMeta
  parser/     OfflineEmlParser
  extractor/  AuthHeaderValidator, UrlDomainAnalyzer, ContentNlpAnalyzer,
              SafeAttachmentInspector, SafeIndicatorRuleEngine, EmailFeatureExtractor
  dataset/    SyntheticEmailGenerator, SyntheticEmailGeneratorV2, DatasetLoader,
              RealCorpusLoader, Deduplicator, GroupBasedSplitter, DataManifestService
  ml/         FeatureSchema, ClassifierFactory, HybridScoringClassifier, ModelBundle,
              ModelStore, ModelTrainer, ModelExperimentRunner, AlphaTuner,
              AlphaSensitivityRunner, AblationStudyRunner, PairedEvaluationRunner,
              StatisticalSignificanceTester, ErrorAnalyzer, Metrics
  report/     CsvReportWriter, ChartGenerator, ChartData, ChartDataLoader,
              ParserCoverageReport, FinalReportWriter, TableFormatter
  util/       PiiAnonymizer, CostMetrics, SafeIoUtil, HashUtil, LogSanitizer
  MainApp.java
src/test/java/com/dt124/        89 JUnit 5 unit/integration/negative tests
```

## Feature schema (45 features)

| Group | Count | Examples |
|---|---:|---|
| Header / Auth | 10 | `received_hops`, `spf_risk`, `dkim_risk`, `dmarc_risk`, `from_return_path_mismatch`, `from_reply_to_mismatch` |
| Paper tyag020 URL/Domain | 8 | `url_count`, `url_ip_count`, `url_free_hosting_abuse`, `url_suspicious_tld`, `url_brand_hyphen`, `url_max_subdomains`, `domain_entropy_max`, `html_anchor_mismatch` |
| Typosquat / IDN | 3 | `url_brand_typosquat`, `url_brand_typosquat_distance`, `url_punycode_idn` |
| GSB blind-spot risk | 1 | `url_gsb_subdomain_blindspot_risk` |
| NLP (EN + VI) | 7 | `nlp_urgency_score`, `nlp_threat_score`, `nlp_credential_request_score`, `nlp_generic_greeting`, `nlp_uppercase_ratio`, `nlp_exclamation_density`, `nlp_html_ratio` |
| Auth risk levels | 4 | `auth_spf_level`, `auth_dkim_level`, `auth_dmarc_level`, `auth_received_chain_risk` |
| Safe attachment | 5 | `att_count`, `att_dangerous_ext`, `att_double_ext`, `att_magic_mismatch`, `att_max_entropy` |
| YARA-style indicators | 5 | `yara_eval_obfuscation`, `yara_base64_blob`, `yara_hidden_login_form`, `yara_onload_js`, `yara_total_hits` |
| Baseline | 3 | `kw_phishing_count`, `url_count`, `subject_len` |

The legacy `FeatureSchema.ALL` remains at **30** features for backward compatibility.
Absolute `Year` is intentionally excluded to prevent temporal leakage. Train/test splits are
**group-disjoint** by sender domain; the real-corpus split additionally stratifies by class so
both classes remain in train and test.

## Models and evaluation

Seven models are compared: Naive Bayes baseline, Logistic baseline, Paper URL-only RF,
Proposed v1 (legacy 30-feature hybrid), **Proposed v2 (45-feature tuned hybrid)**, J48, and
AdaBoostM1. The protocol is 5-fold cross-validation over seeds `42, 100, 2026`, plus a 30%
group-disjoint holdout. Alpha for v2 is tuned by **inner CV on training data only** over
`0.0..0.5`; the outer folds/holdout are untouched.

Required metrics (positive class = phishing): Precision, Recall, Phishing F1, Macro-F1,
ROC-AUC, PR-AUC, FPR and Accuracy, aggregated as mean +/- SD and 95% CI. Supplementary security
metrics: TP/TN/FP/FN, Specificity (`TNR = 1 - FPR`) and MCC. The final report also includes:

- paired t-test over per-fold F1 and McNemar over paired holdout predictions (`alpha=0.05`)
- ablation by feature group
- alpha sensitivity
- PII-safe false-positive / false-negative cases
- parse cost (ms/email, emails/sec) and archive load time separately
- Java2D PNG charts at 300 DPI
- `paper_mapping_table.md` linking RQ1-RQ4 to implementation and artifacts
- `group_holdout.csv` with validation-locked threshold, ECE and Brier score
- `leakage_audit.json` proving SHA/group-disjoint splits and no Year/source-corpus feature
- ROC/PR, confusion-matrix, calibration, feature-importance and EDA PNG charts

## Presentation deck

`Slide/DT124_BaoCao_CuoiKy.pptx` is the final 28-slide presentation deck; it can be rebuilt
with `scripts/build_slides.py` using the committed logo and cover assets in `Slide/assets/`.
`Slide/DT124_Bao_Cao_Giua_Ky_v2cu.pptx` is the earlier committed midterm deck (11 slides),
kept for history. Both use exact paper evidence rendered from `tyag020.pdf` in `assets/paper/`
(page 1 title/abstract, Figures 1-2, and Table 12 - GSB detection).

A 5-minute speaker script is provided as
`Slide/DT124_Kich_Ban_5_Phut.md` and `Slide/DT124_Kich_Ban_5_Phut.docx`
(timing table + per-slide lines + quick Q&A + presentation tips).

Note when cloning: `tyag020.pdf`, `data/raw/`, local notes, and temporary benchmark outputs
are intentionally not committed. The curated evidence in `artifacts/models/` and
`artifacts/final_report/{real,synthetic}/` is committed so the saved scans and report numbers
can be inspected without rerunning the benchmarks. `assets/paper/` already contains the exact
paper crops used by the deck; to re-render them from the PDF, place `tyag020.pdf` in the
repository root.

## Safety & ethics

- Offline only. No WHOIS / DNS / CT-logs / Google Safe Browsing / HTTP requests are issued.
- Attachments are read into RAM with a 5 MB cap (DoS / zip-bomb guard) and never written or run.
- Synthetic corpora use fictional `.test` domains only; no real Enron names/addresses are generated.
- PII (emails, URLs, IPs) is redacted in emitted logs/artifacts via `PiiAnonymizer` /
  `LogSanitizer`; `--anonymize` also anonymizes scan reports.
- Real corpora are streamed in place; no malicious attachment is extracted.
