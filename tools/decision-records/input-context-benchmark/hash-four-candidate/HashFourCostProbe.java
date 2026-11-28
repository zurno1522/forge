package forge.ai;

import com.google.gson.GsonBuilder;
import forge.game.Game;
import forge.game.card.CardCollection;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import forge.view.TraceWriterProbeSink;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Fixed callbacks and pure gate costs; private experimental output, never an exportable game trace. */
public final class HashFourCostProbe {
    private static final com.sun.management.ThreadMXBean THREADS=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();
    private static final com.google.gson.Gson JSON=new GsonBuilder().serializeNulls().create();
    private static volatile Object consumed;
    private static final long SEED=7;
    private static void require(boolean ok,String why) { if(!ok)throw new IllegalStateException(why); }
    private static String hash(Object object) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(JSON.toJson(object).getBytes(StandardCharsets.UTF_8))); }
    private static AiInputAdmission counter(String mode) {
        return mode.equals("BASE")?new AiInputAdmission():new AiInputAdmission(mode.equals("HASH4")?AiInputCaptureConfig.hashFour(SEED):AiInputCaptureConfig.prefix(),1);
    }
    private static Map<String,Object> gate(String mode,int round) {
        AiInputAdmission counter=counter(mode);int warmup=20000,iterations=100000;long selected=0;
        for(int i=0;i<warmup;i++)consumed=counter.next();
        long cpu=THREADS.getCurrentThreadCpuTime(),bytes=THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId());
        for(int i=0;i<iterations;i++){var ticket=counter.next();consumed=ticket;if(ticket.get("status").equals("ADMITTED"))selected++;}
        long allocated=THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId())-bytes,elapsed=THREADS.getCurrentThreadCpuTime()-cpu;
        require(mode.equals("HASH4")?selected>0&&selected<iterations:selected==iterations,"Wrong gate selection");
        return Map.of("kind","GATE","round",round,"iterations",iterations,"warmup",warmup,"cpuNanos",elapsed,"allocatedBytes",allocated,"selected",selected);
    }
    private static Map<String,Object> floor(int round) {
        Object value=new Object();int iterations=100000;
        long cpu=THREADS.getCurrentThreadCpuTime(),bytes=THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId());
        for(int i=0;i<iterations;i++)consumed=value;
        return Map.of("kind","FLOOR","round",round,"iterations",iterations,"cpuNanos",THREADS.getCurrentThreadCpuTime()-cpu,"allocatedBytes",THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId())-bytes);
    }
    @SuppressWarnings("unchecked")
    private static Map<String,Object> capture(String mode,InputContextWorkloadProbe.Workload w,String family,int round,boolean sustained) throws Exception {
        var fixtures=new InputContextWorkloadProbe();Game game=fixtures.fixture(w);Player p=game.getPlayers().get(1);var controller=(PlayerControllerAi)p.getController();
        for(Player actor:game.getPlayers()) {
            var c=(PlayerControllerAi)actor.getController();
            if(mode.equals("BASE"))c.configureInputCapture();else c.configureInputCapture(mode.equals("HASH4")?AiInputCaptureConfig.hashFour(SEED):AiInputCaptureConfig.prefix());
            c.configureObservationAccounting();
        }
        game.setRecordAiDecisions(true);var state=controller.inputContextState();var disclosure=state.disclosures();var prompt=disclosure.prompt();
        CardCollection offered=new CardCollection(),shown=new CardCollection();
        for(Player actor:game.getPlayers())offered.addAll(actor.getCardsIn(ZoneType.Battlefield));
        for(var card:offered){if(shown.size()==32)break;shown.add(card);}disclosure.cards(shown,ZoneType.Battlefield);
        var ability=fixtures.addCardToZone("Lightning Bolt",p,ZoneType.Hand).getFirstSpellAbility();ability.setActivatingPlayer(p);
        long[] callbacks={0},events={0};Map<String,Long> statuses=new LinkedHashMap<>(),admissions=new LinkedHashMap<>(),omissions=new LinkedHashMap<>();
        Map<String,Object>[] retained=new Map[]{null};
        java.util.function.Consumer<Map<String,Object>> receive=c->{
            statuses.merge((String)c.get("status"),1L,Long::sum);admissions.merge((String)((Map<?,?>)c.get("admission")).get("status"),1L,Long::sum);
            for(Object o:(List<?>)c.get("omissions")){var x=(Map<?,?>)o;omissions.merge(x.get("component")+":"+x.get("reason"),1L,Long::sum);}
            if(c.get("policy")!=null)retained[0]=c;
        };
        TraceWriterProbeSink sink=new TraceWriterProbeSink();
        game.observeEventEmission(event->{if(event instanceof AiChoiceEvent choice){events[0]++;if(choice.data().get("inputContext") instanceof Map<?,?> c)receive.accept((Map<String,Object>)c);sink.write(choice.data());}});
        Runnable operation=()->{
            if(family.equals("CAPTURE")){var c=AiInputContext.capture(p,ability,"BEFORE_SELECTOR","RULES_STATE",()->true);receive.accept(c);consumed=c;}
            else if(family.equals("ENTITY")){var result=AiEffectChoiceRecorder.single(p,ability,offered,false,null,()->{callbacks[0]++;return offered.get(0);});require(result==offered.get(0),"Changed entity result");}
            else {int result=AiNumberChoiceRecorder.range(p,ability,"CONTROLLER_NUMBER_RANGE",0,7,()->{callbacks[0]++;return 3;});require(result==3,"Changed number result");}
        };
        int warmup=sustained?0:8,iterations=sustained?1200:32;
        for(int i=0;i<warmup;i++)operation.run();statuses.clear();admissions.clear();omissions.clear();callbacks[0]=events[0]=0;retained[0]=null;
        long before=state.remainingWork(),rng=MyRandom.callCount();
        long cpu=THREADS.getCurrentThreadCpuTime(),bytes=THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId());
        for(int i=0;i<iterations;i++)operation.run();sink.close();
        long allocated=THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId())-bytes,elapsed=THREADS.getCurrentThreadCpuTime()-cpu;
        require(MyRandom.callCount()==rng,"Capture advanced engine RNG");require(game.getEventObservationFailure()==null,"Observation failed");
        require(callbacks[0]==(family.equals("CAPTURE")?0:iterations)&&events[0]==(family.equals("CAPTURE")?0:2L*iterations),"Native lifecycle changed");
        long admitted=admissions.getOrDefault("ADMITTED",0L),sampled=admissions.getOrDefault("SAMPLED_OUT",0L);require(admitted+sampled==iterations,"Missing tickets");
        require(!mode.equals("HASH4")||sampled==omissions.getOrDefault("CONTEXT:ADMISSION_SAMPLED",0L),"Invalid omitted state");
        require(state.remainingWork()<=before,"Replenished budget");
        if(!sustained)require(statuses.getOrDefault("UNAVAILABLE",0L)==sampled,"Unavailable healthy selected capture");
        Map<String,Object> row=new LinkedHashMap<>();row.put("kind","CAPTURE");row.put("workload",w.name());row.put("players",w.players());row.put("chooserId",p.getId());row.put("family",family);row.put("round",round);row.put("sustained",sustained);row.put("iterations",iterations);row.put("warmup",warmup);
        row.put("cpuNanos",elapsed);row.put("allocatedBytes",allocated);row.put("admissions",admissions);row.put("statuses",statuses);row.put("omissions",omissions);row.put("callbacks",callbacks[0]);row.put("events",events[0]);row.put("workBefore",before);row.put("workConsumed",before-state.remainingWork());row.put("remainingWork",state.remainingWork());row.put("writerCharactersIncludingWarmup",sink.characters());
        row.put("lastSelectedPolicySha256",retained[0]==null?null:hash(retained[0].get("policy")));row.put("trainingReady",false);prompt.close();return row;
    }
    public static void main(String[] args) {
        try { run(args);System.exit(0); }
        catch(Throwable failure) {failure.printStackTrace(System.err);System.exit(1);}
    }
    private static void run(String[] args) throws Exception {
        String mode=args[0];require(List.of("BASE","PREFIX","HASH4").contains(mode),"Invalid candidate mode");
        require(THREADS.isThreadAllocatedMemorySupported()&&THREADS.isCurrentThreadCpuTimeSupported(),"Counters unsupported");THREADS.setThreadAllocatedMemoryEnabled(true);THREADS.setThreadCpuTimeEnabled(true);
        new InputContextWorkloadProbe().initializeModel();
        List<Map<String,Object>> rows=new ArrayList<>();
        for(int round=-1;round<4;round++){
            rows.add(floor(round));
            rows.add(gate(mode,round));
            for(var w:List.of(new InputContextWorkloadProbe.Workload("SMALL",2,4,0,"PUBLIC32"),new InputContextWorkloadProbe.Workload("MULTIPLAYER",4,18,8,"PUBLIC32"),new InputContextWorkloadProbe.Workload("CAPPED",4,40,12,"PUBLIC32")))
                for(String family:List.of("CAPTURE","NUMBER","ENTITY"))for(boolean sustained:List.of(false,true))rows.add(capture(mode,w,family,round,sustained));
        }
        Files.writeString(Path.of(args[1]),JSON.toJson(Map.of("scope","ISOLATED_V29_HASH4_COST_CANDIDATE","mode",mode,"observationSeed",SEED,"trainingReady",false,"rows",rows))+"\n");
    }
}
