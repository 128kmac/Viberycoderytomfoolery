package Graphwar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Bots whose shots are not y = f(x): dots, loops, regions, networks, rolling soldiers and extra dimensions. */
final class MoreBrains
{
	private MoreBrains() { }

	/** Implicit curves, left = right: circles, ellipses and lemniscates through the shooter and the targets. */
	static final class Locus extends Brain
	{
		private String rot(double cx, double cy, double a, boolean second)
		{
			double c = Math.cos(a), s = Math.sin(a);
			return second ? "(" + num(-s) + "*" + shift("x", cx) + "+" + num(c) + "*" + shift("y", cy) + ")"
						: "(" + num(c) + "*" + shift("x", cx) + "+" + num(s) + "*" + shift("y", cy) + ")";
		}

		/** g = kind, centre along and across the line to the target, rotation, shape */
		private String write(double[] g, World.Unit t, int kind)
		{
			double mx = (me.x+t.x)/2, my = (me.y+t.y)/2, dx = t.x-me.x, dy = t.y-me.y;
			if(kind == 0)		// circle: the centre must be as far from me as from the target
			{
				double cx = mx-dy*g[0], cy = my+dx*g[0], q = sq(me.x-cx)+sq(me.y-cy);
				return shift("x", cx) + "^2+" + shift("y", cy) + "^2=" + num(q);
			}
			double a = g[3], c = Math.cos(a), s = Math.sin(a);
			double cx = mx+g[1]*dx-g[0]*dy, cy = my+g[1]*dy+g[0]*dx;
			double X1 = c*(me.x-cx)+s*(me.y-cy), Y1 = -s*(me.x-cx)+c*(me.y-cy), X2 = c*(t.x-cx)+s*(t.y-cy), Y2 = -s*(t.x-cx)+c*(t.y-cy);
			String X = rot(cx, cy, a, false), Y = rot(cx, cy, a, true);
			if(kind == 1)		// ellipse through both: X^2 + k Y^2 = q
			{
				double k = (X1*X1-X2*X2)/(Y2*Y2-Y1*Y1);
				if(!(k > 0.03 && k < 30)) return null;
				return X + "^2+" + num(k) + "*" + Y + "^2=" + num(X1*X1+k*Y1*Y1);
			}
			// (X^2+Y^2)^2 = p X^2 - q Y^2, a lemniscate (figure eight) through both
			double r1 = sq(X1*X1+Y1*Y1), r2 = sq(X2*X2+Y2*Y2), det = -X1*X1*Y2*Y2+X2*X2*Y1*Y1;
			double p = (-r1*Y2*Y2+r2*Y1*Y1)/det, q = (X1*X1*r2-X2*X2*r1)/det;
			if(!(p > 1 && q > 0.1 && p < 3000 && q < 3000)) return null;
			return "(" + X + "^2+" + Y + "^2)^2=" + num(p) + "*" + X + "^2-" + num(q) + "*" + Y + "^2";
		}

		private static double sq(double v) { return v*v; }
		private int kind;
		double style(Flight f) { return kind*40; }

		void search()
		{
			while(!timeUp() && !(perfect() && tries > 300))
			{
				World.Unit t = foes.get(r.nextInt(foes.size()));
				kind = r.nextInt(3);
				double[] g = {gauss(0.8), gauss(0.35), 0, between(0, Math.PI)};
				double v = -1e18;
				for(int i=0; i<25 && !timeUp(); i++)
				{
					double[] c = g.clone();
					if(i > 0) { c[0] += gauss(0.15); c[1] += gauss(0.1); c[3] += gauss(0.2); }
					String s = write(c, t, kind);
					if(s == null) { if(i == 0) break; continue; }
					double e = attempt(s);
					if(e > v) { v = e; g = c; }
				}
			}
		}
	}

	/** Fires separate dots that hop over rocks. Between the exact hits the sequence is sampled chaos. */
	static final class Dot extends Brain
	{
		private final boolean high;
		Dot(boolean high) { this.high = high; }

		void search()
		{
			while(!timeUp() && !(perfect() && tries > 80))
			{
				List<World.Unit> l = new ArrayList<World.Unit>(foes);
				Collections.shuffle(l, r);
				int k = 1+r.nextInt(Math.min(maxTargets, l.size())), s = 4+r.nextInt(7);
				double[] at = new double[k+1], x = new double[k+1], y = new double[k+1];
				x[0] = me.x; y[0] = me.y;
				for(int i=1; i<=k; i++) { at[i] = i*s; x[i] = l.get(i-1).x; y[i] = l.get(i-1).y; }
				double calm = Math.max(0.3, 3-tries*0.004);
				String w = "sin(" + num(Math.PI/s) + "*n)";
				String q = "x(n)=" + hinges(at, x, "n") + "+" + num(gauss(calm*0.5)) + "*" + w + "*sin(" + num(between(1, 3)) + "*n^2)";
				q += "; y(n)=" + hinges(at, y, "n") + "+" + num(gauss(calm)) + "*" + w + "*sin(" + num(between(1, 3)) + "*n^2)";
				if(high) q += "; z(n)=" + num(between(4, 9)) + "*abs(" + w + ")";
				attempt(q);
			}
		}
	}

	/** 3D Bot: |t - 1| makes sharp turns, sin(t) the corkscrew, z(t) flies over the rocks. 4D Bot steps around them along w(t). */
	static final class Space extends Brain
	{
		private final boolean four;
		Space(boolean four) { this.four = four; }

		void search()
		{
			while(!timeUp() && !(perfect() && tries > 60))
			{
				List<World.Unit> l = new ArrayList<World.Unit>(foes);
				Collections.shuffle(l, r);
				int k = 1+r.nextInt(Math.min(Math.min(9, maxTargets), l.size()));
				double[] at = new double[k+1], x = new double[k+1], y = new double[k+1];
				x[0] = me.x; y[0] = me.y;
				for(int i=1; i<=k; i++) { at[i] = i; x[i] = l.get(i-1).x; y[i] = l.get(i-1).y; }
				double c = between(0.15, 1.3);
				int turns = 2+r.nextInt(5);
				String wave = num(2*Math.PI*turns) + "*t)", hop = "abs(sin(" + num(Math.PI) + "*t))";
				String s = "x(t)=" + hinges(at, x, "t") + "+" + num(c) + "*sin(" + wave + "; y(t)=" + hinges(at, y, "t") + "+" + num(c) + "*cos(" + wave;
				s += four ? "; z(t)=" + num(between(1, 3)) + "*" + hop + "*sin(" + wave + "^2; w(t)=" + num(between(5, 9)) + "*" + hop
						: "; z(t)=" + num(between(5, 14)) + "*" + hop;
				attempt(s);
			}
		}
	}

	/** Draws a picture whose outline runs through the target. (He never described this one; this is a guess from its name.) */
	static final class Draw extends Brain
	{
		static final String[][] SHAPES = {
			{"16*sin(S)^3", "13*cos(S)-5*cos(2*S)-2*cos(3*S)-cos(4*S)"},		// heart
			{"2*cos(S)+5*cos(0.66667*S)", "2*sin(S)-5*sin(0.66667*S)"},			// five-pointed star
			{"cos(2*S)*cos(S)", "cos(2*S)*sin(S)"},								// flower
			{"sin(S)", "sin(2*S)"},												// bow
			{"S*cos(3*S)", "S*sin(3*S)"},										// spiral
			{"cos(S)*(1+0.3*cos(5*S))", "sin(S)*(1+0.3*cos(5*S))"}};			// splat
		static final double[] SPAN = {6.3, 18.9, 6.3, 6.3, 6.3, 6.3};

		void search() throws MalformedFunction
		{
			Expr[][] e = new Expr[SHAPES.length][2];
			for(int i=0; i<e.length; i++) for(int j=0; j<2; j++) e[i][j] = Expr.parse(SHAPES[i][j].replace("S", "x"));
			while(!timeUp() && !(perfect() && tries > 150))
			{
				int k = r.nextInt(SHAPES.length);
				World.Unit t = foes.get(r.nextInt(foes.size()));
				double a = between(0.1, SPAN[k]), b = a+SPAN[k]*between(0.08, 0.95), f = r.nextBoolean() ? 1 : -1;
				double dx = e[k][0].eval(b)-e[k][0].eval(a), dy = f*(e[k][1].eval(b)-e[k][1].eval(a)), q = dx*dx+dy*dy;
				if(q < 0.01) continue;
				// turn and scale the picture so that the pen starts here and passes the target
				double X = t.x-me.x, Y = t.y-me.y, c = (X*dx+Y*dy)/q, s = (Y*dx-X*dy)/q;
				String in = "(" + num(a) + "+" + num(SPAN[k]/10) + "*t)", gx = "(" + SHAPES[k][0].replace("S", in) + ")", gy = "(" + SHAPES[k][1].replace("S", in) + ")";
				attempt("x(t)=" + num(c) + "*" + gx + "+" + num(-s*f) + "*" + gy + "; y(t)=" + num(s) + "*" + gx + "+" + num(c*f) + "*" + gy);
			}
		}
	}

	/** Shades a region: under 4% of the board, touching no rock. Everybody inside is hit. */
	static final class Inequality extends Brain
	{
		void search()
		{
			while(!timeUp() && !perfect())
			{
				final World.Unit t = pick();
				final double half = Math.abs(t.x-me.x)/2+0.5, mid = (t.x+me.x)/2;
				if(t.x-me.x < 0.8) { attempt("x-x<1"); continue; }
				climb(new Writer() { public String write(double[] g)
				{
					String f = bump(g[0], g[1], 1+Math.abs(g[2])) + "+" + bump(g[3], g[4], 1+Math.abs(g[5]));
					double m, c;
					try
					{
						Expr e = Expr.parse(f);
						m = (t.y-me.y-e.eval(t.x)+e.eval(me.x))/(t.x-me.x);
						c = me.y-m*me.x-e.eval(me.x);
					}
					catch(MalformedFunction x) { return "0<0"; }
					// thin enough to fit between the rocks on its way
					double wide = 0.28+0.3*Math.abs(Math.sin(g[6]));
					return "(" + shift("x", mid) + "/" + num(half) + ")^20+((y-(" + num(m) + "*x+" + num(c) + "+" + f + "))/" + num(wide) + ")^2<1";
				} }, new double[]{gauss(5), between(me.x, t.x), gauss(3), gauss(3), between(me.x, t.x), gauss(3), gauss(1)},
				new double[]{1.2, 1.5, 0.7, 1.2, 1.5, 0.7, 0.4}, 50, true);
			}
		}

		double score(Flight f)
		{
			if(f.valid) return super.score(f);
			return -900;
		}
	}

	/** The soap film: the shortest network to its targets, where every junction meets at 120 degrees (a Steiner tree). */
	static final class Web extends Brain
	{
		private double[][] p; private List<int[]> edges; private int fixed;

		private void build(List<double[]> ends)
		{
			fixed = ends.size();
			p = new double[2*fixed][];
			for(int i=0; i<fixed; i++) p[i] = ends.get(i);
			edges = new ArrayList<int[]>();
			edges.add(new int[]{0, 1});
			int next = fixed;
			for(int i=2; i<fixed; i++)
			{
				// join the new end to the edge where it costs least
				int best = 0; double cost = 1e9;
				for(int k=0; k<edges.size(); k++)
				{
					double[] a = p[edges.get(k)[0]], b = p[edges.get(k)[1]], f = fermat(a, b, p[i]);
					double c = d(a, f)+d(b, f)+d(p[i], f)-d(a, b);
					if(c < cost) { cost = c; best = k; }
				}
				int[] e = edges.remove(best);
				p[next] = fermat(p[e[0]], p[e[1]], p[i]);
				edges.add(new int[]{e[0], next}); edges.add(new int[]{next, e[1]}); edges.add(new int[]{next, i});
				next++;
				for(int it=0; it<60; it++) for(int s=fixed; s<next; s++)
				{
					double[][] n = new double[3][]; int c = 0;
					for(int[] q : edges) { if(q[0] == s) n[c++] = p[q[1]]; else if(q[1] == s) n[c++] = p[q[0]]; }
					p[s] = fermat(n[0], n[1], n[2]);
				}
			}
		}

		private static double d(double[] a, double[] b) { return Math.hypot(a[0]-b[0], a[1]-b[1]); }

		/** The point with the least total distance to three others. */
		private static double[] fermat(double[] a, double[] b, double[] c)
		{
			double[][] v = {a, b, c};
			for(int i=0; i<3; i++)		// a corner of 120 degrees or more is the answer itself
			{
				double[] o = v[i], q = v[(i+1)%3], s = v[(i+2)%3];
				double l = d(o, q)*d(o, s);
				if(l < 1e-9 || ((q[0]-o[0])*(s[0]-o[0])+(q[1]-o[1])*(s[1]-o[1]))/l <= -0.5) return o.clone();
			}
			double x = (a[0]+b[0]+c[0])/3, y = (a[1]+b[1]+c[1])/3;
			for(int it=0; it<50; it++)
			{
				double sx = 0, sy = 0, sw = 0;
				for(double[] q : v) { double k = 1/(Math.hypot(q[0]-x, q[1]-y)+1e-9); sx += q[0]*k; sy += q[1]*k; sw += k; }
				x = sx/sw; y = sy/sw;
			}
			return new double[]{x, y};
		}

		void search()
		{
			while(!timeUp() && !(perfect() && tries > 100))
			{
				List<World.Unit> l = new ArrayList<World.Unit>(foes);
				Collections.shuffle(l, r);
				int k = 1+r.nextInt(Math.min(Math.min(maxTargets+1, 10), l.size()));
				List<double[]> ends = new ArrayList<double[]>();
				ends.add(new double[]{me.x, me.y});
				for(int i=0; i<k; i++) ends.add(new double[]{l.get(i).x, l.get(i).y});
				for(int i=r.nextInt(4); i>0; i--)		// extra anchors pull the film around rocks
				{
					double[] a = {between(me.x-4, 24), between(-14, 14)};
					if(w.clearance(a[0], a[1]) > 0.5) ends.add(a);
				}
				build(ends);
				// start with a strand that leaves the shooter
				List<int[]> order = new ArrayList<int[]>();
				for(int[] e : edges) if(d(p[e[0]], p[0]) < 0.01 || d(p[e[1]], p[0]) < 0.01) order.add(0, e); else order.add(e);
				String s = "web: ";
				int c = 0;
				for(int[] e : order)
				{
					double[] a = p[e[0]], b = p[e[1]];
					if(d(a, b) < 0.03) continue;
					if(c == 0 && d(b, p[0]) < 0.01) { double[] q = a; a = b; b = q; }
					s += (c++ > 0 ? "; " : "") + f(a[0]) + "," + f(a[1]) + ">" + f(b[0]) + "," + f(b[1]);
				}
				if(c > 0) attempt(s);
			}
		}

		private static String f(double v) { return String.format(java.util.Locale.US, "%.3f", v); }
	}

	/** Never attacks. Every shot at its parry field is thrown back; on its turn it recharges a field. */
	static final class Parry extends Brain
	{
		void search() { attempt("parry"); bestScore = 1; }
	}

	/** Does not shoot. He rolls, banks off the walls and knocks the others into the rocks. */
	static final class Bill extends Brain
	{
		void search()
		{
			double base = r.nextDouble();
			attempt("roll(" + num(between(0, 6.28)) + ",0.02)");		// at worst he just fidgets
			for(int i=0; i<240 && !timeUp(); i++) attempt("roll(" + num((i+base)*Math.PI/120) + ",1)");
			while(!timeUp() && !perfect()) attempt("roll(" + num(between(0, 2*Math.PI)) + "," + plain(between(0.05, 1)) + ")");
		}
	}

	private static String plain(double v) { return String.format(java.util.Locale.US, "%.4f", v); }

	/** Fires a straight line. The board does the curving. */
	static final class Manifold extends Brain
	{
		static final String[] BOARDS = {"mobius", "torus", "klein", "gyroid", "trefoil"};

		void search()
		{
			while(!timeUp() && !(perfect() && tries > 100))
			{
				World.Unit t = pick();
				String b = BOARDS[r.nextInt(BOARDS.length)];
				double a = between(0.8, 7), k = between(0.15, 1.4);
				double[] o = Flight.bend(b, 0);
				double last = 0;
				for(double u=0; u<60; u+=0.1)		// where along the line does the board carry it past the target's x?
				{
					double e = me.x+u+a*(Flight.bend(b, k*u)[0]-o[0])-t.x;
					if(u > 1 && e*last < 0)
					{
						double lo = u-0.1, hi = u;
						for(int i=0; i<20; i++) { double q = (lo+hi)/2; if((me.x+q+a*(Flight.bend(b, k*q)[0]-o[0])-t.x)*last < 0) hi = q; else lo = q; }
						double m = (t.y-me.y-a*(Flight.bend(b, k*hi)[1]-o[1]))/hi;
						attempt(b + "(" + plain(a) + "," + plain(k) + "): y=" + num(m) + "*x");
						if(timeUp()) return;
					}
					last = e;
				}
			}
		}

	}

	/** A plain wave y = a*sin(b*x+c)+d*x on a board that is folded into a fractal again and again. */
	static final class Fractal extends Brain
	{
		static final String[] FOLDS = {"menger", "mandelbox", "mandelbulb"};

		void search() throws MalformedFunction
		{
			while(!timeUp() && !(perfect() && tries > 150))
			{
				final World.Unit t = pick();
				final String fold = FOLDS[r.nextInt(3)] + "(" + (3+r.nextInt(2)) + "): y=";
				climb(new Writer() { public String write(double[] g)
				{
					String s = num(g[0]) + "*sin(" + num(g[1]) + "*x+" + num(g[2]) + ")";
					double m = (t.y-me.y)/Math.max(0.8, t.x-me.x);
					for(int i=0; i<5; i++) m += miss(fold + num(m) + "*x+" + s, t)/Math.max(0.8, t.x-me.x);
					return fold + num(m) + "*x+" + s;
				} }, new double[]{gauss(4), between(0.08, 0.7), between(0, 6.28)}, new double[]{1, 0.07, 0.4}, 40, true);
			}
		}

		private double miss(String s, World.Unit t)
		{
			try { return t.y-Flight.heightAt(Shot.parse(s), w, t.x); } catch(MalformedFunction e) { return 0; }
		}
	}

	/** tau says which turn the shot lands in. Whoever is hit there never fired afterwards, so his victims come back. */
	static final class Time extends Brain
	{
		void search()
		{
			List<World.Unit> ts = new ArrayList<World.Unit>();
			List<Integer> when = new ArrayList<Integer>();
			for(World.Unit u : w.units)
			{
				if(u.team == me.team || u.x < me.x+0.8) continue;
				int first = 0;
				for(World.Kill k : w.history.kills) if(k.killer == u.soldier && (first == 0 || k.turn < first)) first = k.turn;
				if(first > 0) { for(int i=0; i<4; i++) { ts.add(u); when.add(first); } }
				if(u.alive) { ts.add(u); when.add(Math.max(1, w.turn-r.nextInt(4))); }
			}
			while(!timeUp() && !ts.isEmpty() && !(perfect() && tries > 400))
			{
				int i = r.nextInt(ts.size());
				World.Unit t = ts.get(i);
				String f = bump(gauss(5), between(me.x, t.x), between(0.8, 5));
				if(r.nextBoolean()) f += "+" + bump(gauss(4), between(me.x, t.x), between(0.8, 5));
				attempt("y=" + aim(f, t) + "; tau=" + when.get(i));
			}
		}
	}
}
