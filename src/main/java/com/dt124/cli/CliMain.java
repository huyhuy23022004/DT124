package com.dt124.cli;

import com.dt124.config.AppConfig;

import java.nio.file.Path;

/**
 * DT124 command-line entry point. Pure CLI; no GUI, no network.
 */
public final class CliMain {

    public static void main(String[] args) {
        int code = run(args);
        if (code != 0) {
            System.exit(code);
        }
    }

    public static int run(String[] args) {
        if (args == null || args.length == 0 || "--help".equals(args[0]) || "-h".equals(args[0])) {
            usage();
            return 0;
        }
        String command = args[0].toLowerCase();
        String[] rest = new String[args.length - 1];
        System.arraycopy(args, 1, rest, 0, rest.length);
        CliArgs cli = new CliArgs(rest);
        Path root = Path.of("").toAbsolutePath();
        AppConfig config = AppConfig.load(root.resolve("configs/experiment_config.json"));
        try {
            return switch (command) {
                case "scan-file" -> new ScanFileCommand().run(root, config, cli);
                case "scan-dir" -> new ScanDirCommand().run(root, config, cli);
                case "reproduce" -> new ReproduceCommand().run(root, config, cli);
                case "benchmark" -> new BenchmarkCommand().run(root, config, cli);
                case "replot" -> new ReplotCommand().run(root, config, cli);
                case "demo" -> new BenchmarkCommand().run(root, config, new CliArgs(new String[]{"--mode", "synthetic"}));
                default -> {
                    System.err.println("[cli] unknown command: " + command);
                    usage();
                    yield 2;
                }
            };
        } catch (Exception e) {
            System.err.println("[cli] " + e.getClass().getSimpleName() + ": " + e.getMessage());
            return 4;
        }
    }

    private static void usage() {
        System.out.println("""
                DT124 - Offline Phishing Email Analysis CLI
                Usage:
                  scan-file  --input <file.eml> [--out report.json] [--anonymize] [--model path]
                  scan-dir   --input <folder> --out <summary.csv> [--anonymize] [--model path]
                  reproduce  --mode <synthetic|real|all> [--out dir] [--max-benign N] [--max-phishing N] [--full]
                  benchmark  --mode <synthetic|real|all> [--out dir] [--max-benign N] [--max-phishing N] [--full]
                  replot     --dir <artifacts/final_report/real|synthetic>  Re-render charts only
                  demo       Run the synthetic v2 benchmark
                  --help     Show this help
                Scanning requires an existing DT124 model. Use --model to select a bundle.
                The tool is 100% offline and zero-execution; attachments are never written or run.
                """);
    }
}
