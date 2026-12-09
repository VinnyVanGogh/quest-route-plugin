package com.vinnyvangogh.questroute;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Guards {@code tools/windows/Run-QuestRoute.cmd} against drifting from this
 * repository's tag naming, GitHub repository name, plugin package path, and
 * pinned JDK checksum.
 */
public class WindowsLauncherTest
{
	private static final Path LAUNCHER = Path.of("tools/windows/Run-QuestRoute.cmd");
	private static final Path PLUGIN_PROPS = Path.of("runelite-plugin.properties");
	private static final String EXPECTED_REPO = "quest-route-plugin";

	private static final Pattern SOURCE_REF = Pattern.compile("(?m)^\\$SourceRef\\s*=\\s*'([^']+)'\\s*$");
	private static final Pattern SOURCE_URL = Pattern.compile(
		"(?m)^\\$SourceUrl\\s*=\\s*\"https://github\\.com/([^/]+)/([^/]+)/archive/refs/tags/\\$SourceRef\\.zip\"\\s*$");
	private static final Pattern TEST_CHECKOUT_PATH = Pattern.compile(
		"Join-Path\\s+\\$dir\\s+'(src\\\\main\\\\java\\\\[^']+)'");
	private static final Pattern JDK_URL = Pattern.compile("(?m)^\\$JdkUrl\\s*=\\s*'([^']+)'\\s*$");
	private static final Pattern JDK_SHA256 = Pattern.compile("(?m)^\\$JdkSha256\\s*=\\s*'([0-9a-fA-F]{64})'\\s*$");
	private static final Pattern GITHUB_REMOTE = Pattern.compile(
		"(?:https://github\\.com/|git@github\\.com:)([^/\\s]+)/([^/\\s]+?)(?:\\.git)?\\s*$");

	@Test
	public void launcherExistsAndDropsOldQuestpathName() throws IOException
	{
		assertTrue("Windows launcher missing: " + LAUNCHER, Files.isRegularFile(LAUNCHER));
		String content = readLauncher();
		assertFalse("Launcher still mentions old questpath name",
			content.toLowerCase(Locale.ROOT).contains("questpath"));
	}

	@Test
	public void sourceRefMatchesReleaseTagAndHasReleaseNotes() throws IOException
	{
		String ref = matchGroup(SOURCE_REF, readLauncher(), 1, "$SourceRef");
		assertTrue("Unexpected $SourceRef format: " + ref, ref.matches("qr-test-\\d+"));

		Path releaseNotes = Path.of("docs/release-notes", ref + ".md");
		assertTrue("Missing release notes for " + ref + ": " + releaseNotes, Files.isRegularFile(releaseNotes));
		assertTrue("Release notes must not be empty: " + releaseNotes, Files.size(releaseNotes) > 0);
	}

	@Test
	public void sourceUrlMatchesRepoOwnerAndName() throws IOException
	{
		String content = readLauncher();
		Matcher m = SOURCE_URL.matcher(content);
		assertTrue("$SourceUrl must point to GitHub tag archive using $SourceRef", m.find());
		String owner = m.group(1);
		String repo = m.group(2);

		Properties props = loadPluginProperties();
		assertEquals("Launcher GitHub owner must match plugin author", props.getProperty("author"), owner);
		assertEquals("Launcher GitHub repo name must match renamed repository", EXPECTED_REPO, repo);

		Optional<String> originSlug = readOriginGitHubSlug();
		if (originSlug.isPresent())
		{
			assertEquals("Launcher owner/repo must match git origin remote",
				originSlug.get().toLowerCase(Locale.ROOT),
				(owner + "/" + repo).toLowerCase(Locale.ROOT));
		}
	}

	@Test
	public void testCheckoutPathMatchesPluginPackageAndExists() throws IOException
	{
		String winPath = matchGroup(TEST_CHECKOUT_PATH, readLauncher(), 1, "Test-Checkout source path");
		String normalizedPath = winPath.replace('\\', '/');

		Properties props = loadPluginProperties();
		String pluginClass = props.getProperty("plugins", "").trim();
		int lastDot = pluginClass.lastIndexOf('.');
		assertTrue("Invalid plugins entry in runelite-plugin.properties: " + pluginClass, lastDot > 0);
		String expectedPackagePath = "src/main/java/" + pluginClass.substring(0, lastDot).replace('.', '/');

		assertEquals("Test-Checkout path must match plugin package in runelite-plugin.properties",
			expectedPackagePath, normalizedPath);
		assertTrue("Test-Checkout package directory does not exist: " + normalizedPath,
			Files.isDirectory(Path.of(normalizedPath)));
		assertTrue("gradlew.bat checked by Test-Checkout must exist at repo root",
			Files.isRegularFile(Path.of("gradlew.bat")));
	}

	@Test
	public void jdkPinAndSha256VerificationStayIntact() throws IOException
	{
		String content = readLauncher();
		String jdkUrl = matchGroup(JDK_URL, content, 1, "$JdkUrl");
		assertTrue("Expected Temurin JDK 11 URL: " + jdkUrl,
			jdkUrl.startsWith("https://github.com/adoptium/temurin11-binaries/"));
		matchGroup(JDK_SHA256, content, 1, "$JdkSha256");
		assertTrue("Assert-Sha256 function missing", content.contains("function Assert-Sha256"));
		assertTrue("JDK download checksum verification missing",
			content.contains("Assert-Sha256 -Path $part -Expected $JdkSha256"));
	}

	private static String readLauncher() throws IOException
	{
		return Files.readString(LAUNCHER, StandardCharsets.UTF_8);
	}

	private static Properties loadPluginProperties() throws IOException
	{
		Properties props = new Properties();
		try (Reader reader = Files.newBufferedReader(PLUGIN_PROPS, StandardCharsets.UTF_8))
		{
			props.load(reader);
		}
		return props;
	}

	private static String matchGroup(Pattern pattern, String content, int group, String label)
	{
		Matcher m = pattern.matcher(content);
		assertTrue("Missing or malformed " + label + " in " + LAUNCHER, m.find());
		return m.group(group);
	}

	/**
	 * Reads {@code owner/repo} from git {@code origin} when a local git config
	 * is accessible (normal checkout or worktree). Returns empty in source
	 * archives without {@code .git} or when a parent worktree config is outside
	 * a sandbox.
	 */
	private static Optional<String> readOriginGitHubSlug()
	{
		Optional<Path> configPath = resolveGitConfig(Path.of(".git"));
		if (configPath.isEmpty())
		{
			return Optional.empty();
		}
		try
		{
			boolean inOrigin = false;
			for (String raw : Files.readAllLines(configPath.get(), StandardCharsets.UTF_8))
			{
				String line = raw.trim();
				if (line.startsWith("["))
				{
					inOrigin = line.equals("[remote \"origin\"]");
				}
				else if (inOrigin && line.startsWith("url"))
				{
					int eq = line.indexOf('=');
					if (eq > 0)
					{
						Matcher m = GITHUB_REMOTE.matcher(line.substring(eq + 1).trim());
						if (m.find())
						{
							return Optional.of(m.group(1) + "/" + m.group(2));
						}
					}
				}
			}
		}
		catch (IOException | SecurityException ignored)
		{
			return Optional.empty();
		}
		return Optional.empty();
	}

	private static Optional<Path> resolveGitConfig(Path dotGit)
	{
		try
		{
			if (Files.isDirectory(dotGit))
			{
				Path cfg = dotGit.resolve("config");
				return Files.isReadable(cfg) ? Optional.of(cfg) : Optional.empty();
			}
			if (!Files.isRegularFile(dotGit) || !Files.isReadable(dotGit))
			{
				return Optional.empty();
			}
			String firstLine = Files.readString(dotGit, StandardCharsets.UTF_8).trim();
			if (!firstLine.startsWith("gitdir:"))
			{
				return Optional.empty();
			}
			Path gitDir = Path.of(firstLine.substring("gitdir:".length()).trim()).normalize();
			Path commonDirFile = gitDir.resolve("commondir");
			Path baseDir = Files.isReadable(commonDirFile)
				? gitDir.resolve(Files.readString(commonDirFile, StandardCharsets.UTF_8).trim()).normalize()
				: gitDir;
			Path cfg = baseDir.resolve("config");
			return Files.isReadable(cfg) ? Optional.of(cfg) : Optional.empty();
		}
		catch (IOException | SecurityException ignored)
		{
			return Optional.empty();
		}
	}
}
