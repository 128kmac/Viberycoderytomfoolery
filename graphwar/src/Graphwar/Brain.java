package Graphwar;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import GraphServer.Constants;

/** Shared by all bots: try an equation, score it, remember the best one. Subclasses decide what to try. */
abstract class Brain
{
	World w;
	World.Unit me;
	List<World.Unit> foes = new ArrayList<World.Unit>(), friends = new ArrayList<World.Unit>();
	final Random r = new Random();
	int level, maxTargets, tries, budget;
	long deadline;
	volatile boolean stopped;

	String best;
	double bestScore, bestAngle;
	Flight bestFlight;

	abstract void search() throws Exception;

	/** Extra points for hitting in this bot's own style. */
	double style(Flight f) { return 0; }

	/** Most bots walk straight into a parry; that is how Parry Bot wins. */
	boolean seesShields() { return false; }

	final void think(World world, int level, long millis)
	{
		w = seesShields() ? world : world.unaware(); me = w.me; this.level = level;
		for(World.Unit u : w.units)
			if(u.alive && u != me) (u.team == me.team ? friends : foes).add(u);
		maxTargets = level > 9000 ? 99 : Math.max(1, 1 + level/50);
		budget = level > 9000 ? Integer.MAX_VALUE : 300 + 60*Math.max(0, level);
		deadline = System.currentTimeMillis() + millis;
		best = null; bestScore = -1e18;
		try { search(); }
		catch(Exception e) { e.printStackTrace(); }
		if(best == null || bestScore < -500)	// nothing safe to fire: shoot the ground
			for(String s : new String[]{"(-300)*x", "300*x", "(-80)*x", "80*x"}) attempt(s);
	}

	boolean timeUp() { return stopped || tries >= budget || System.currentTimeMillis() > deadline; }

	/** All enemies, or as many as this level may take at once, go down without hurting a friend. */
	boolean perfect()
	{
		if(bestFlight == null || bestScore < 900) return false;
		int k = 0;
		for(Flight.Hit h : bestFlight.hits) if(h.unit.team != me.team) k++;
		return k >= Math.min(foes.size(), maxTargets);
	}

	double score(Flight f)
	{
		int kills = 0, bad = 0, self = 0, back = 0;
		for(Flight.Hit h : f.hits)
		{
			if(h.unit == me) self++;
			else if(h.unit.team == me.team) bad++;
			else
			{
				if(h.unit.alive) kills++;
				if(h.tau > 0) for(World.Kill k : w.history.kills)
					if(k.killer == h.unit.soldier && k.turn >= h.tau && !k.victim.isAlive() && teamOf(k.victim) == me.team) back++;
			}
		}
		double v = 1000*kills + 700*back - 2600*bad - 1300*self;
		if(kills+back == 0) v += 30*f.usedShields.size() - 10*Math.min(f.nearest, 60);		// wearing down a parry is better than nothing
		else v += style(f);
		return v;
	}

	private int teamOf(Soldier s) { for(World.Unit u : w.units) if(u.soldier == s) return u.team; return 0; }

	static int encoded(String s)
	{
		try { return URLEncoder.encode(s, "UTF-8").length(); } catch(Exception e) { return 1<<20; }
	}

	/** Scores an equation. If it is the best so far, checks it with the game's exact physics before keeping it. */
	double attempt(String s)
	{
		tries++;
		try
		{
			Shot shot = Shot.parse(s);
			if(shot.kind != Shot.EXPLICIT)
			{
				double v = score(Flight.fly(shot, w, 0, Flight.COARSE));
				if(v > bestScore && encoded(s) < Shot.MAX_LENGTH)
				{
					Flight f = Flight.fly(Shot.parse(s), w, 0, Flight.FINE);
					double e = f.valid ? score(f) : -1e9;
					if(e > bestScore) keep(s, 0, f, e);
				}
				return v;
			}
			double v = score(rough(shot));
			if(v > bestScore) verify(s, shot.f);
			return v;
		}
		catch(MalformedFunction e) { return -1e9; }
	}

	/** Bots always think in terms of y = f(x), whatever the game mode. */
	private World plain;
	private Flight rough(Shot s)
	{
		if(w.mode == Constants.NORMAL_FUNC) return Flight.fly(s, w, 0, Flight.COARSE);
		if(plain == null) plain = w.inMode(Constants.NORMAL_FUNC);
		return Flight.fly(s, plain, 0, Flight.COARSE);
	}

	private void verify(String s, Expr f) throws MalformedFunction
	{
		double angle = 0;
		if(w.mode != Constants.NORMAL_FUNC)
		{
			Expr d = f.smooth(w.mode == Constants.FST_ODE ? 1e-5 : 2e-3).diff();
			if(w.mode == Constants.SND_ODE)
			{
				for(int i=0; i<40; i++) angle = Math.atan(d.eval(me.x+World.R*Math.cos(angle)));
				d = d.diff();
			}
			s = d.toString();
		}
		if(encoded(s) >= Shot.MAX_LENGTH) return;
		Flight fl = Flight.fly(Shot.parse(s), w, angle, Flight.FINE);
		if(fl.unstable) return;
		double e = score(fl);
		if(e > bestScore) keep(s, angle, fl, e);
	}

	private void keep(String s, double angle, Flight f, double v) { best = s; bestAngle = angle; bestFlight = f; bestScore = v; }

	// ------------------------------------------------------------------ helpers for writing equations

	static String num(double v) { return Expr.fmt(Math.round(v*1e5)/1e5); }
	static String sum(String a, String b) { return b.isEmpty() ? a : a.isEmpty() ? b : a + "+" + b; }
	static String shift(String v, double c) { return "(" + v + (c > 0 ? "-" + num(c) : "+" + num(-c)) + ")"; }
	static String bump(double h, double c, double s) { return num(h) + "*e^(-(" + shift("x", c) + "/" + num(s) + ")^2)"; }

	double between(double a, double b) { return a + (b-a)*r.nextDouble(); }
	double gauss(double s) { return s*r.nextGaussian(); }
	World.Unit pick() { List<World.Unit> l = ahead(); return l.isEmpty() ? foes.get(r.nextInt(foes.size())) : l.get(r.nextInt(l.size())); }

	/** Enemies a curve that only moves forward can reach. */
	List<World.Unit> ahead()
	{
		List<World.Unit> l = new ArrayList<World.Unit>();
		for(World.Unit u : foes) if(u.x > me.x+0.8) l.add(u);
		Collections.sort(l, new Comparator<World.Unit>() { public int compare(World.Unit a, World.Unit b) { return Double.compare(a.x, b.x); } });
		return l;
	}

	/** Adds the slope m*x that makes g(x) run through the target. */
	String aim(String g, World.Unit t, double dy)
	{
		double m = slope(g, t.x, t.y+dy);
		return g.isEmpty() ? num(m) + "*x" : num(m) + "*x+" + g;
	}
	String aim(String g, World.Unit t) { return aim(g, t, between(-0.25, 0.25)); }

	double slope(String g, double tx, double ty)
	{
		Expr e;
		try { e = Expr.parse(g.isEmpty() ? "0" : g); } catch(MalformedFunction x) { return 0; }
		if(tx-me.x < 0.6) return (ty-me.y)/0.6;
		double m = (ty-me.y)/(tx-me.x), a = Math.atan(m), h = 0.01;
		for(int i=0; i<6; i++)
		{
			double xe = me.x+World.R*Math.cos(a), ye = me.y+World.R*Math.sin(a);
			m = ((ty-ye)-(e.eval(tx)-e.eval(xe)))/(tx-xe);
			a = Math.atan(m+(e.eval(xe+h)-e.eval(xe))/h);
		}
		return m;
	}

	/** The piecewise line through the points, written as a*v + sum of c*|v - k|. Constant term left out. */
	static String hinges(double[] k, double[] v, String var)
	{
		int n = k.length-1;
		double[] m = new double[n];
		for(int i=0; i<n; i++) m[i] = (v[i+1]-v[i])/(k[i+1]-k[i]);
		String s = num((m[0]+m[n-1])/2) + "*" + var;
		for(int i=1; i<n; i++)
		{
			double d = (m[i]-m[i-1])/2;
			if(Math.abs(d) > 1e-5) s += "+" + num(d) + "*abs" + shift(var, k[i]);
		}
		return s;
	}

	/** Simple evolutionary climb over a vector of numbers. */
	interface Writer { String write(double[] g); }

	void climb(Writer wr, double[] start, double[] sigma, int rounds, boolean untilPerfect)
	{
		double[] g = start;
		double v = attempt(wr.write(g)), step = 1;
		for(int i=0; i<rounds && !timeUp() && !(untilPerfect && perfect()); i++)
		{
			double[] c = g.clone();
			for(int j=0; j<c.length; j++) if(r.nextInt(3) != 0) c[j] += gauss(sigma[j]*step);
			double e = attempt(wr.write(c));
			if(e > v) { v = e; g = c; step = Math.min(1.5, step*1.3); } else step = Math.max(0.05, step*0.97);
		}
	}
}
