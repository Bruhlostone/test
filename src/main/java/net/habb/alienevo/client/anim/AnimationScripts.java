package net.habb.alienevo.client.anim;

import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Runs the addon's original KubeJS animation scripts, so poses and timings are the ones the authors wrote.
 * This class stands in for the parts of KubeJS and Palladium 4 those scripts call. It knows nothing about
 * Minecraft: everything about the game comes in through {@link Host}.
 */
public final class AnimationScripts {
    public static final int HEAD = 0, CHEST = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5, BODY = 6;
    public static final int PARTS = 7;
    public static final int X = 0, Y = 1, Z = 2, X_ROT = 3, Y_ROT = 4, Z_ROT = 5, X_SCALE = 6, Y_SCALE = 7, Z_SCALE = 8;
    public static final int FIELDS = 9;
    public static final int SET = 0, ADD = 1;

    /** One change to one value of one part, blended in by {@code multiplier}. */
    public record Op(int part, int field, int type, float value, float multiplier) {
        public void apply(float[][] pose) {
            float current = pose[part][field];
            if (type == SET) {
                pose[part][field] = current + (value - current) * multiplier;
            } else if (field >= X_SCALE) {
                pose[part][field] = current * (1 + (value - 1) * multiplier);
            } else {
                pose[part][field] = current + value * multiplier;
            }
        }
    }

    public interface Host {
        boolean isEnabled(String power, String ability);

        boolean hasPower(String power);

        /** The ability's animation timer as {value at this partial tick, maximum}, or null if it has none. */
        float[] timer(String power, String ability, float partialTick);

        boolean crouching();

        String camera();

        void camera(String mode);

        boolean viewBobbing();

        void viewBobbing(boolean on);
    }

    /** An animation written in Java. */
    public interface Native {
        void animate(boolean firstPerson, float partialTick, List<Op> out);
    }

    private record Animation(String id, String power, int priority, Function script, Native code, boolean body) {
    }

    private final ContextFactory factory = new ContextFactory() {
        @Override
        protected Context makeContext() {
            Context context = super.makeContext();
            context.setOptimizationLevel(-1);
            context.setLanguageVersion(Context.VERSION_ES6);
            return context;
        }
    };

    private final Map<String, Animation> registry = new LinkedHashMap<>();
    private final List<Animation> sorted = new ArrayList<>();
    private final Set<String> reported = new HashSet<>();
    private final java.util.function.Consumer<String> log;
    private Scriptable scope;
    private Scriptable model;
    private Function run;
    private Function tick;
    private Function reset;
    private Host host;

    public AnimationScripts(java.util.function.Consumer<String> log) {
        this.log = log;
        Context context = factory.enterContext();
        try {
            scope = context.initSafeStandardObjects();
            bindHost();
            context.evaluateString(scope, PRELUDE, "prelude", 1, null);
            model = (Scriptable) ScriptableObject.getProperty(scope, "__model");
            run = (Function) ScriptableObject.getProperty(scope, "__run");
            tick = (Function) ScriptableObject.getProperty(scope, "__tick");
            reset = (Function) ScriptableObject.getProperty(scope, "__reset");
        } finally {
            Context.exit();
        }
    }

    /** Evaluates one script file. Files share a scope, as they did under KubeJS. */
    public void load(String name, String source) {
        Context context = factory.enterContext();
        try {
            context.evaluateString(scope, source, name, 1, null);
            collect();
        } catch (RuntimeException e) {
            log.accept("Animation script " + name + " did not load: " + e.getMessage());
        } finally {
            Context.exit();
        }
    }

    public void add(String id, int priority, Native code, boolean body) {
        registry.put(id, new Animation(id, null, priority, null, code, body));
        sort();
    }

    public int size() {
        return registry.size();
    }

    /**
     * Runs every animation the player has the power for, in priority order. Each one sees the pose the
     * earlier ones produced. {@code pose} is changed in place and the applied changes are returned.
     */
    public List<Op> run(Host host, float[][] pose, boolean firstPerson, float partialTick, boolean bodyOnly) {
        List<Op> applied = new ArrayList<>();
        Map<String, Boolean> powers = new java.util.HashMap<>();
        this.host = host;
        Context context = factory.enterContext();
        try {
            for (Animation animation : sorted) {
                if (bodyOnly && !animation.body) {
                    continue;
                }
                if (animation.power != null && !powers.computeIfAbsent(animation.power, host::hasPower)) {
                    continue;
                }
                List<Op> ops = new ArrayList<>();
                try {
                    if (animation.code != null) {
                        animation.code.animate(firstPerson, partialTick, ops);
                    } else {
                        writeModel(pose);
                        Object result = run.call(context, scope, scope,
                                new Object[]{animation.script, firstPerson, (double) partialTick});
                        readOps((Scriptable) result, ops);
                    }
                } catch (RuntimeException e) {
                    report(animation.id, e);
                    continue;
                }
                for (Op op : ops) {
                    op.apply(pose);
                    applied.add(op);
                }
            }
        } finally {
            Context.exit();
            this.host = null;
        }
        return applied;
    }

    /** Runs the scripts' client tick handlers. */
    public void tick(Host host) {
        this.host = host;
        Context context = factory.enterContext();
        try {
            tick.call(context, scope, scope, new Object[0]);
        } catch (RuntimeException e) {
            report("client tick", e);
        } finally {
            Context.exit();
            this.host = null;
        }
    }

    /** Forgets what the scripts stored about the player. */
    public void reset() {
        Context context = factory.enterContext();
        try {
            reset.call(context, scope, scope, new Object[0]);
        } finally {
            Context.exit();
        }
    }

    private void report(String what, RuntimeException e) {
        if (reported.add(what)) {
            log.accept("Animation " + what + " failed: " + e.getMessage());
        }
    }

    private void sort() {
        sorted.clear();
        sorted.addAll(registry.values());
        sorted.sort(Comparator.comparingInt(Animation::priority));
    }

    private void collect() {
        Scriptable pending = (Scriptable) ScriptableObject.getProperty(scope, "__pending");
        int length = length(pending);
        for (int i = 0; i < length; i++) {
            Scriptable entry = (Scriptable) pending.get(i, pending);
            String id = id(string(entry, "id"));
            Function script = (Function) ScriptableObject.getProperty(entry, "fn");
            int priority = (int) number(ScriptableObject.getProperty(entry, "priority"));
            boolean body = Boolean.TRUE.equals(ScriptableObject.getProperty(entry, "body"));
            registry.put(id, new Animation(id, id(string(entry, "power")), priority, script, null, body));
        }
        pending.put("length", pending, 0);
        sort();
    }

    private static String id(String id) {
        return id.indexOf(':') < 0 ? "minecraft:" + id : id;
    }

    private void writeModel(float[][] pose) {
        String[] names = {"head", "body", "rightArm", "leftArm", "rightLeg", "leftLeg"};
        String[] fields = {"x", "y", "z", "xRot", "yRot", "zRot"};
        for (int part = 0; part < names.length; part++) {
            Scriptable target = (Scriptable) model.get(names[part], model);
            for (int field = 0; field < fields.length; field++) {
                target.put(fields[field], target, (double) pose[part][field]);
            }
        }
    }

    /** The prelude returns a flat list: part, field, type, value, easing name, progress. */
    private void readOps(Scriptable list, List<Op> out) {
        int length = length(list);
        for (int i = 0; i + 5 < length; i += 6) {
            Object easing = list.get(i + 4, list);
            float multiplier = easing == null || easing instanceof Undefined ? 1F
                    : Easing.apply(easing.toString(), (float) number(list.get(i + 5, list)));
            float value = (float) number(list.get(i + 3, list));
            if (Float.isFinite(value) && Float.isFinite(multiplier)) {
                out.add(new Op((int) number(list.get(i, list)), (int) number(list.get(i + 1, list)),
                        (int) number(list.get(i + 2, list)), value, multiplier));
            }
        }
    }

    private static int length(Scriptable array) {
        return (int) number(ScriptableObject.getProperty(array, "length"));
    }

    private static double number(Object value) {
        return value instanceof Number number ? number.doubleValue() : Context.toNumber(value);
    }

    private static String string(Scriptable object, String key) {
        return Context.toString(ScriptableObject.getProperty(object, key));
    }

    private interface Call {
        Object call(Object[] args);
    }

    private void bind(String name, Call call) {
        BaseFunction function = new BaseFunction(scope, ScriptableObject.getFunctionPrototype(scope)) {
            @Override
            public Object call(Context context, Scriptable callScope, Scriptable self, Object[] args) {
                Object result = call.call(args);
                return result == null ? Undefined.instance : result;
            }
        };
        ScriptableObject.putProperty(scope, name, function);
    }

    private static String arg(Object[] args, int index) {
        return index < args.length ? Context.toString(args[index]) : "";
    }

    private void bindHost() {
        bind("__isEnabled", args -> host != null && host.isEnabled(id(arg(args, 0)), arg(args, 1)));
        bind("__hasPower", args -> host != null && host.hasPower(id(arg(args, 0))));
        bind("__crouching", args -> host != null && host.crouching());
        bind("__camera", args -> host == null ? "first_person" : host.camera());
        bind("__setCamera", args -> {
            if (host != null) {
                host.camera(arg(args, 0));
            }
            return null;
        });
        bind("__bobbing", args -> host != null && host.viewBobbing());
        bind("__setBobbing", args -> {
            if (host != null) {
                host.viewBobbing(Context.toBoolean(args.length > 0 ? args[0] : null));
            }
            return null;
        });
        // power, ability, partial tick and optionally a start and end tick; returns progress from 0 to 1
        bind("__timer", args -> {
            if (host == null || args.length < 3) {
                return 0.0;
            }
            float[] timer = host.timer(id(arg(args, 0)), arg(args, 1), (float) number(args[2]));
            if (timer == null) {
                return 0.0;
            }
            if (args.length >= 5) {
                float start = (float) number(args[3]);
                float span = (float) number(args[4]) - start;
                return (double) (Math.max(0, Math.min(timer[0] - start, span)) / span);
            }
            return (double) (timer[1] == 0 ? 0 : timer[0] / timer[1]);
        });
    }

    private static final String PRELUDE = """
            var __pending = [], __ticks = [];
            var __ignore = function () {};
            var PalladiumEvents = {
                registerAnimations: function (register) {
                    register({
                        registerForPower: function (id, power, priority, fn) {
                            var source = String(fn);
                            __pending.push({id: String(id), power: String(power), priority: priority, fn: fn,
                                body: source.indexOf("'body'") >= 0 || source.indexOf('"body"') >= 0});
                        }
                    });
                },
                registerGuiOverlays: __ignore,
                registerPropertiesClientSided: __ignore,
                renderPowerScreen: __ignore
            };
            var ClientEvents = { tick: function (fn) { __ticks.push(fn); } };
            var ItemEvents = { firstLeftClicked: __ignore };

            var animationUtil = {
                getAnimationTimerAbilityValue: function (player, power, ability, partialTick, start, end) {
                    return arguments.length > 4 ? __timer(power, ability, partialTick, start, end)
                            : __timer(power, ability, partialTick);
                }
            };
            var abilityUtil = {
                isEnabled: function (player, power, ability) { return __isEnabled(power, ability); },
                hasPower: function (player, power) { return __hasPower(power); }
            };
            var palladium = { abilities: { isEnabled: abilityUtil.isEnabled } };

            var __player = { persistentData: {}, isCrouching: function () { return __crouching(); } };
            var Client = {
                options: {
                    getCameraType: function () { return __camera(); },
                    setCameraType: function (mode) { __setCamera(mode); },
                    bobView: function () {
                        return {
                            get: function () { return __bobbing(); },
                            set: function (on) { __setBobbing(on); }
                        };
                    }
                }
            };

            var __names = {head: 0, chest: 1, right_arm: 2, left_arm: 3, right_leg: 4, left_leg: 5, body: 6};

            function __Part(index) {
                this.index = index;
                this.ops = [];
                this.easing = undefined;
                this.progress = 0;
            }
            (function (p) {
                function define(name, field, type) {
                    p[name] = function (value) {
                        this.ops.push(field, type, +value);
                        return this;
                    };
                }
                var axes = ['X', 'Y', 'Z'];
                for (var i = 0; i < 3; i++) {
                    (function (axis, n) {
                        define('set' + axis, n, 0);
                        define('translate' + axis, n, 0);
                        define('move' + axis, n, 1);
                        define('set' + axis + 'Rot', 3 + n, 0);
                        define('rotate' + axis, 3 + n, 1);
                        define('scale' + axis, 6 + n, 1);
                        p['set' + axis + 'RotDegrees'] = function (d) { return this['set' + axis + 'Rot'](d * Math.PI / 180); };
                        p['rotate' + axis + 'Degrees'] = function (d) { return this['rotate' + axis](d * Math.PI / 180); };
                    })(axes[i], i);
                }
                p.animate = function (easing, progress) {
                    this.easing = String(easing);
                    this.progress = +progress;
                    return this;
                };
            })(__Part.prototype);

            var __model = {head: {}, body: {}, rightArm: {}, leftArm: {}, rightLeg: {}, leftLeg: {}};
            var __parts, __firstPerson = false, __partialTick = 0;
            var __builder = {
                getPlayer: function () { return __player; },
                getPartialTicks: function () { return __partialTick; },
                isFirstPerson: function () { return __firstPerson; },
                getModel: function () { return __model; },
                get: function (name) {
                    var index = __names[String(name).toLowerCase()];
                    if (index === undefined) {
                        throw new Error('unknown model part ' + name);
                    }
                    for (var i = 0; i < __parts.length; i++) {
                        if (__parts[i].index === index) {
                            return __parts[i];
                        }
                    }
                    var part = new __Part(index);
                    __parts.push(part);
                    return part;
                }
            };

            function __run(fn, firstPerson, partialTick) {
                __parts = [];
                __firstPerson = firstPerson;
                __partialTick = partialTick;
                fn(__builder);
                var out = [];
                for (var i = 0; i < __parts.length; i++) {
                    var part = __parts[i];
                    for (var j = 0; j < part.ops.length; j += 3) {
                        out.push(part.index, part.ops[j], part.ops[j + 1], part.ops[j + 2], part.easing, part.progress);
                    }
                }
                return out;
            }

            function __tick() {
                var event = {player: __player};
                for (var i = 0; i < __ticks.length; i++) {
                    __ticks[i](event);
                }
            }

            function __reset() {
                __player.persistentData = {};
            }
            """;
}
