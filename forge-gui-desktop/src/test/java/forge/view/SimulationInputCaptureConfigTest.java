package forge.view;

import forge.ai.AiInputCaptureConfig;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import java.util.List;
import java.util.Map;

public class SimulationInputCaptureConfigTest {
    @Test(groups={"UnitTest","fast"}) public void defaultAndExplicitPrefixRemainPrefix() {
        Assert.assertEquals(SimulateMatch.inputCaptureConfig(Map.of()),AiInputCaptureConfig.prefix());
        Assert.assertEquals(SimulateMatch.inputCaptureConfig(Map.of("input-policy",List.of("prefix"),"log-decisions",List.of("decisions.jsonl"))),AiInputCaptureConfig.prefix());
    }
    @Test(groups={"UnitTest","fast"}) public void observationSeedIsAnExplicitLongIndependentOfGameSeed() {
        for(long seed:List.of(0L,7L,Long.MAX_VALUE)) {
            var config=SimulateMatch.inputCaptureConfig(Map.of("input-policy",List.of("hash4"),"observation-seed",List.of(Long.toString(seed)),"s",List.of("11"),"log-game",List.of("full.jsonl")));
            Assert.assertEquals(config,AiInputCaptureConfig.hashFour(seed));
            Assert.assertNotEquals(config,AiInputCaptureConfig.hashFour(11));
        }
    }
    @DataProvider public Object[][] invalidOptions() {
        return new Object[][]{
            {Map.of("input-policy",List.of("unknown"))},
            {Map.of("input-policy",List.of())},
            {Map.of("input-policy",List.of("prefix","hash4"))},
            {Map.of("input-policy",List.of("hash4"))},
            {Map.of("observation-seed",List.of("0"))},
            {Map.of("input-policy",List.of("prefix"),"observation-seed",List.of("0"))},
            {Map.of("input-policy",List.of("hash4"),"observation-seed",List.of())},
            {Map.of("input-policy",List.of("hash4"),"observation-seed",List.of("0","1"))},
            {Map.of("input-policy",List.of("hash4"),"observation-seed",List.of("-1"))},
            {Map.of("input-policy",List.of("hash4"),"observation-seed",List.of("9223372036854775808"))},
            {Map.of("input-policy",List.of("hash4"),"observation-seed",List.of("1.0"))},
            {Map.of("input-policy",List.of("hash4"),"observation-seed",List.of("not-a-seed"))}
        };
    }
    @Test(dataProvider="invalidOptions",groups={"UnitTest","fast"})
    public void badOptionsAreRejectedEvenWithoutTracing(final Map<String,List<String>> options) {
        Assert.expectThrows(IllegalArgumentException.class,()->SimulateMatch.inputCaptureConfig(options));
        var withOutput=new java.util.HashMap<>(options);withOutput.put("log-decisions",List.of("decisions.jsonl"));
        Assert.expectThrows(IllegalArgumentException.class,()->SimulateMatch.inputCaptureConfig(withOutput));
    }
    @Test(groups={"UnitTest","fast"}) public void explicitPoliciesRequireStructuredOutput() {
        Assert.expectThrows(IllegalArgumentException.class,()->SimulateMatch.inputCaptureConfig(Map.of("input-policy",List.of("hash4"),"observation-seed",List.of("7"))));
        Assert.expectThrows(IllegalArgumentException.class,()->SimulateMatch.inputCaptureConfig(Map.of("input-policy",List.of("prefix"))));
    }
}
