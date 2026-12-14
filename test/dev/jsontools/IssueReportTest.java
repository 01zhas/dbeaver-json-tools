package dev.jsontools;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class IssueReportTest {
	@Test
	public void reportHasOnlyPluginVersionsAndPlatform() {
		assertEquals("Plugin: X 1.0\nDBeaver: 26.2\nPlatform: Linux amd64\n\nWhat happened:\n", IssueReport.text("X", "1.0", "26.2", "Linux amd64"));
	}
}
