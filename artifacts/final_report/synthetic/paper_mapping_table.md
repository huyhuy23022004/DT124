# Paper mapping - tyag020 (RQ1-RQ4) vs DT124 offline proxy

Paper: Agarwal & Vasek (2026), DOI 10.1093/cybsec/tyag020.

| RQ | Metric | Paper | DT124 offline | Comparable |
|---|---|---|---|---|
| RQ1 | Newly registered phishing domains | 15126 | 250 emails / 51 hosts | proxy (scale differs) |
| RQ1 | Valid TLS (%) | 79.30 | 100.00 (https-URL proxy) | different definition |
| RQ1 | Domains with >50 certs | 190 | n/a (CT logs required online) | n/a |
| RQ1 | Cloudflare proxy (%) | 26.00 | n/a (live DNS/ASN required) | n/a |
| RQ1 | Free-hosting abuse | qualitative (Firebase web.app) | 23.53% | reproducible proxy |
| RQ2 | Brand + hyphen domains | qualitative (pay-ap[.]com) | 39.22% | reproducible proxy |
| RQ3 | Mean active lifetime (days) | 8.60 | n/a (longitudinal DNS required) | n/a |
| RQ3 | Re-registered domains (%) | 25.70 | n/a (historical WHOIS required) | n/a |
| RQ4 | Subdomain blind spot | API vs transparency report | 52.00% emails on subdomains | proxy |

Selected alpha (inner CV): **0.40**. Online-only metrics are marked n/a, not fabricated.

## Limitations

The real benchmark pairs Enron (1999-2002) benign mail with modern Phishing Pot phishing mail. After excluding Year and normalizing authentication fields, the two sources still differ in era, headers, language, and URL usage. A near-perfect real-data score therefore measures source/era separability, not deployment performance; the group-disjoint split is reported as a leakage check. A fair deployment estimate requires a same-era benign corpus.

### Era-Agnostic Subset

`Ablation v2: Era-Agnostic` removes raw auth missingness/failure/risk, hop counts, reply-to free-mail, and HTML/text ratio (`spf_missing`, `dkim_missing`, `dmarc_missing`, `spf_fail`, `dkim_fail`, `dmarc_fail`, `spf_risk`, `dkim_risk`, `dmarc_risk`, `received_hops`, `received_hops_bucket`, `reply_to_free_mail`, `nlp_html_text_ratio`). Compare this row with `Ablation v2: Full` to see how much of the real-data score is source/era separability rather than phishing semantics.
