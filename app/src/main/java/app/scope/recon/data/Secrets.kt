package app.scope.recon.data

/**
 * Credential-shaped string detection.
 *
 * High-signal patterns only, each with a cheap substring marker so the regex
 * engine never has to touch 60 patterns across a megabyte of source. Values are
 * masked before they are shown or stored.
 */
object Secrets {

    private class Pat(
        val kind: String,
        val severity: String,
        val marker: String,
        val re: Regex
    )

    private fun p(kind: String, sev: String, marker: String, body: String) =
        Pat(kind, sev, marker, Regex(body))

    private val PATTERNS: List<Pat> = listOf(
        // ---------------------------------------------------------- cloud
        p("AWS ACCESS KEY", "high", "AKIA", """\b(AKIA|ASIA)[0-9A-Z]{16}\b"""),
        p("AWS SECRET", "critical", "aws", """(?i)aws[_\- ]?(?:secret|private)[_\- ]?(?:access)?[_\- ]?key["']?\s*[:=]\s*["']?([A-Za-z0-9/+]{40})"""),
        p("AWS SESSION TOKEN", "high", "aws_session", """(?i)aws_session_token["']?\s*[:=]\s*["']?([A-Za-z0-9/+=]{100,})"""),
        p("GOOGLE API KEY", "high", "AIza", """\b(AIza[0-9A-Za-z\-_]{35})\b"""),
        p("GOOGLE OAUTH SECRET", "critical", "GOCSPX", """\b(GOCSPX-[0-9A-Za-z\-_]{28})\b"""),
        p("GCP SERVICE ACCOUNT", "critical", "service_account", """"type"\s*:\s*"service_account""""),
        p("AZURE ACCOUNT KEY", "critical", "AccountKey", """AccountKey=([A-Za-z0-9+/=]{60,})"""),
        p("AZURE SAS TOKEN", "high", "sig=", """[?&]sig=([A-Za-z0-9%+/=]{40,})"""),
        p("AZURE CLIENT SECRET", "high", "client_secret", """(?i)client_secret["']?\s*[:=]\s*["']([A-Za-z0-9~._\-]{34,})["']"""),
        p("DIGITALOCEAN TOKEN", "critical", "dop_v1", """\b(dop_v1_[a-f0-9]{64})\b"""),
        p("DIGITALOCEAN OAUTH", "critical", "doo_v1", """\b(doo_v1_[a-f0-9]{64})\b"""),
        p("CLOUDFLARE TOKEN", "high", "cloudflare", """(?i)cloudflare[_\- ]?(?:api[_\- ]?)?(?:token|key)["']?\s*[:=]\s*["']([A-Za-z0-9_\-]{37,})["']"""),
        p("VERCEL TOKEN", "high", "vercel", """(?i)vercel[_\- ]?token["']?\s*[:=]\s*["']([A-Za-z0-9]{24})["']"""),
        p("NETLIFY TOKEN", "high", "netlify", """(?i)netlify[_\- ]?(?:token|auth)["']?\s*[:=]\s*["']([a-f0-9]{40,})["']"""),
        p("HEROKU KEY", "high", "heroku", """(?i)heroku.{0,24}["']([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})["']"""),

        // -------------------------------------------------------- payments
        p("STRIPE LIVE SECRET", "critical", "sk_live_", """\b(sk_live_[0-9a-zA-Z]{24,})\b"""),
        p("STRIPE TEST SECRET", "medium", "sk_test_", """\b(sk_test_[0-9a-zA-Z]{24,})\b"""),
        p("STRIPE RESTRICTED", "high", "rk_live_", """\b(rk_live_[0-9a-zA-Z]{24,})\b"""),
        p("RAZORPAY KEY", "high", "rzp_", """\b(rzp_(?:live|test)_[A-Za-z0-9]{14,})\b"""),
        p("RAZORPAY SECRET", "critical", "razorpay", """(?i)razorpay.{0,40}["']([a-z0-9]{24,32})["']"""),
        p("PAYPAL CLIENT", "high", "paypal", """(?i)paypal.{0,40}["'](A[A-Za-z0-9_\-]{79})["']"""),
        p("SQUARE TOKEN", "critical", "sq0atp", """\b(sq0atp-[A-Za-z0-9_\-]{22})\b"""),
        p("SQUARE OAUTH", "critical", "sq0csp", """\b(sq0csp-[A-Za-z0-9_\-]{43})\b"""),
        p("BRAINTREE KEY", "high", "braintree", """(?i)braintree.{0,40}["']([a-z0-9]{32})["']"""),
        p("EASEBUZZ KEY", "high", "easebuzz", """(?i)easebuzz.{0,40}["']([A-Z0-9]{10,20})["']"""),
        p("PHONEPE SALT", "high", "phonepe", """(?i)phonepe.{0,40}["']([A-Za-z0-9\-]{36})["']"""),

        // ------------------------------------------------------------ comms
        p("SLACK TOKEN", "critical", "xox", """\b(xox[baprs]-[0-9A-Za-z\-]{10,72})\b"""),
        p("SLACK WEBHOOK", "high", "hooks.slack.com", """(https://hooks\.slack\.com/services/T[A-Z0-9]{6,}/B[A-Z0-9]{6,}/[A-Za-z0-9]{20,})"""),
        p("DISCORD WEBHOOK", "high", "discord", """(https://(?:discord|discordapp)\.com/api/webhooks/\d{10,}/[A-Za-z0-9_\-]{40,})"""),
        p("TELEGRAM BOT", "high", "api.telegram", """(https://api\.telegram\.org/bot\d{8,10}:AA[A-Za-z0-9_\-]{30,})"""),
        p("TWILIO SID", "medium", "AC", """\b(AC[a-f0-9]{32})\b"""),
        p("TWILIO AUTH", "critical", "twilio", """(?i)twilio.{0,30}["']([a-f0-9]{32})["']"""),
        p("SENDGRID KEY", "critical", "SG.", """\b(SG\.[A-Za-z0-9_\-]{22}\.[A-Za-z0-9_\-]{43})\b"""),
        p("MAILGUN KEY", "high", "key-", """\b(key-[a-f0-9]{32})\b"""),
        p("MAILCHIMP KEY", "high", "us", """\b([a-f0-9]{32}-us\d{1,2})\b"""),
        p("POSTMARK TOKEN", "high", "postmark", """(?i)postmark.{0,30}["']([a-f0-9\-]{36})["']"""),
        p("FCM SERVER KEY", "critical", "AAAA", """\b(AAAA[A-Za-z0-9_\-]{7}:[A-Za-z0-9_\-]{140,})\b"""),

        // ------------------------------------------------------ code hosts
        p("GITHUB TOKEN", "critical", "gh", """\b(gh[pousr]_[A-Za-z0-9]{36,})\b"""),
        p("GITHUB PAT", "critical", "github_pat", """\b(github_pat_[A-Za-z0-9_]{82})\b"""),
        p("GITLAB TOKEN", "critical", "glpat", """\b(glpat-[A-Za-z0-9_\-]{20,})\b"""),
        p("NPM TOKEN", "high", "npm_", """\b(npm_[A-Za-z0-9]{36})\b"""),
        p("PYPI TOKEN", "high", "pypi-", """\b(pypi-AgEIcHlwaS5vcmc[A-Za-z0-9_\-]{50,})\b"""),
        p("SHOPIFY TOKEN", "critical", "shpat", """\b(shp(?:at|ss|ca|pa)_[a-f0-9]{32})\b"""),
        p("HUGGINGFACE TOKEN", "high", "hf_", """\b(hf_[A-Za-z0-9]{34,})\b"""),

        // ------------------------------------------------------------ ai
        p("OPENAI KEY", "critical", "sk-proj", """\b(sk-proj-[A-Za-z0-9_\-]{40,})\b"""),
        p("OPENAI LEGACY", "critical", "T3BlbkFJ", """\b(sk-[A-Za-z0-9]{20}T3BlbkFJ[A-Za-z0-9]{20})\b"""),
        p("ANTHROPIC KEY", "critical", "sk-ant", """\b(sk-ant-[A-Za-z0-9_\-]{80,})\b"""),

        // --------------------------------------------------------- identity
        p("CLERK SECRET", "critical", "clerk", """(?i)clerk.{0,30}["'](sk_(?:live|test)_[A-Za-z0-9]{30,})["']"""),
        p("AUTH0 SECRET", "high", "auth0", """(?i)auth0.{0,40}["']([A-Za-z0-9_\-]{32,})["']"""),
        p("SUPABASE SERVICE", "critical", "supabase", """(?i)supabase.{0,40}["'](eyJ[A-Za-z0-9_\-]{20,}\.[A-Za-z0-9_\-]{20,}\.[A-Za-z0-9_\-]{20,})["']"""),
        p("JWT", "medium", "eyJ", """\b(eyJ[A-Za-z0-9_\-]{8,}\.[A-Za-z0-9_\-]{8,}\.[A-Za-z0-9_\-]{8,})\b"""),
        p("BASIC AUTH", "high", "Basic ", """(?i)authorization["']?\s*[:=]\s*["']?basic\s+([A-Za-z0-9+/=]{16,})"""),
        p("BEARER TOKEN", "high", "Bearer ", """(?i)authorization["']?\s*[:=]\s*["']?bearer\s+([A-Za-z0-9_\-.=]{20,})"""),

        // ------------------------------------------------------ databases
        p("DATABASE URI", "critical", "://", """(?i)\b((?:mysql|postgres(?:ql)?|mongodb(?:\+srv)?|redis|amqp|mssql)://[^\s"'<>]{10,})"""),
        p("PASSWORD IN URI", "high", "://", """(?i)\b(?:https?|ftp|mysql|postgres|mongodb|redis)://[^:@\s"']+:([^@\s"']{3,})@"""),
        p("LARAVEL APP KEY", "critical", "base64:", """\b(base64:[A-Za-z0-9+/=]{40,})"""),
        p("DJANGO SECRET", "critical", "SECRET_KEY", """(?i)SECRET_KEY["']?\s*[:=]\s*["']([^"']{24,})["']"""),
        p("WP DB PASSWORD", "critical", "DB_PASSWORD", """(?i)DB_PASSWORD["']?\s*,\s*["']([^"']{6,})["']"""),
        p("PRIVATE KEY BLOCK", "critical", "PRIVATE KEY", """-----BEGIN (?:RSA |EC |OPENSSH |DSA |PGP )?PRIVATE KEY-----"""),
        p("SSH PUBLIC KEY", "low", "ssh-rsa", """(ssh-rsa AAAA[0-9A-Za-z+/=]{100,})"""),

        // ----------------------------------------------------- observability
        p("SENTRY DSN", "medium", "ingest.sentry.io", """(https://[a-f0-9]{32}@o\d+\.ingest\.sentry\.io/\d+)"""),
        p("NEW RELIC KEY", "high", "NRAK-", """\b(NRAK-[A-Z0-9]{27})\b"""),
        p("DATADOG KEY", "high", "datadog", """(?i)datadog.{0,30}["']([a-f0-9]{32})["']"""),
        p("PAGERDUTY KEY", "high", "pagerduty", """(?i)pagerduty.{0,30}["']([A-Za-z0-9_+\-]{20})["']"""),
        p("MAPBOX TOKEN", "medium", "pk.", """\b(pk\.[A-Za-z0-9]{60,}\.[A-Za-z0-9]{20,})"""),
        p("ALGOLIA KEY", "high", "algolia", """(?i)algolia.{0,30}["']([a-f0-9]{32})["']"""),
        p("CLOUDINARY URI", "high", "cloudinary://", """(cloudinary://\d+:[A-Za-z0-9_\-]+@[a-z0-9\-]+)"""),

        // --------------------------------------------------------- generic
        p("GENERIC SECRET", "medium", "api", """(?i)(?:api[_\-]?key|secret[_\-]?key|access[_\-]?token|auth[_\-]?token|password|passwd)["']?\s*[:=]\s*["']([A-Za-z0-9_\-./+=]{20,64})["']""")
    )

    fun mask(value: String): String {
        val v = value.trim()
        if (v.length <= 8) return "*".repeat(v.length.coerceAtLeast(4))
        if (v.length <= 16) return v.take(2) + "*".repeat(v.length - 4) + v.takeLast(2)
        return v.take(6) + "…" + v.takeLast(4)
    }

    /**
     * Scan [text] and append findings to [out]. [seen] dedupes across pages.
     * Returns the number of new findings.
     */
    fun scan(
        text: String,
        where: String,
        out: MutableList<SecretHit>,
        seen: MutableSet<String>,
        limit: Int = 60
    ): Int {
        if (text.isBlank() || out.size >= limit) return 0
        var added = 0
        for (pat in PATTERNS) {
            if (out.size >= limit) break
            if (!text.contains(pat.marker, ignoreCase = true)) continue
            var perPattern = 0
            for (m in pat.re.findAll(text)) {
                if (perPattern >= 4 || out.size >= limit) break
                val value = (m.groupValues.getOrNull(1) ?: m.value).trim()
                if (value.length < 8) continue
                val key = pat.kind + ":" + value.take(24)
                if (!seen.add(key)) continue
                out.add(SecretHit(pat.kind, mask(value), where, pat.severity))
                perPattern++
                added++
            }
        }
        return added
    }
}
