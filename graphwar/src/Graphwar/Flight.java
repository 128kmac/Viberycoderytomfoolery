package Graphwar;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import GraphServer.Constants;

/** The path of a shot through a World: every point it visits, who it hits and when. Both the game and the bots use this. */
final class Flight
{
	static final double ROCK_HEIGHT = 3, HIT_HEIGHT = 0.6, SHIELD_HEIGHT = 1, WALL_W = 1;
	static final double SHIELD_RADIUS = 24*World.G;
	static final double FINE = 0.03, COARSE = 0.09;
	static final int MAX_POINTS = Constants.FUNC_MAX_STEPS;
	private static final double MAX_ARC = 260;

	static final class Hit
	{
		World.Unit unit, by;
		int step, tau;
	}

	double[] x = new double[1024], y = new double[1024], z;
	int[] prev = new int[1024];			// the point this one is joined to, or -1
	int n;
	boolean dots, region, valid = true;
	boolean unstable;			// the launch angle never settled, so rounding decides where this goes
	double fireAngle, length;
	int velocity = Constants.FUNCTION_VELOCITY;
	final List<Hit> hits = new ArrayList<Hit>();
	final List<double[]> ends = new ArrayList<double[]>();
	final List<Object[]> usedShields = new ArrayList<Object[]>();	// unit, step
	final List<World.Unit> movers = new ArrayList<World.Unit>();
	final List<float[][]> moves = new ArrayList<float[][]>();		// pixel positions per step
	double nearest = 1e9;			// closest approach to a living enemy of the shooter
	boolean recharge;

	private final World w;
	private double res;

	private Flight(World w) { this.w = w; }

	static Flight fly(Shot s, World w, double angle, double res)
	{
		Flight f = new Flight(w);
		f.res = res;
		f.run(s, angle);
		if(f.n == 0) f.push(w.me.x, w.me.y, 0, -1);
		return f;
	}

	private int push(double px, double py, double pz, int from)
	{
		if(n == x.length)
		{
			x = Arrays.copyOf(x, n*2); y = Arrays.copyOf(y, n*2); prev = Arrays.copyOf(prev, n*2);
			if(z != null) z = Arrays.copyOf(z, n*2);
		}
		if(pz != 0 && z == null) z = new double[x.length];
		x[n] = px; y[n] = py; prev[n] = from;
		if(z != null) z[n] = pz;
		if(from >= 0) length += Math.hypot(px-x[from], py-y[from]);
		return n++;
	}

	private void run(Shot s, double angle)
	{
		switch(s.kind)
		{
			case Shot.EXPLICIT:
			case Shot.FRACTAL:
			case Shot.TIME: explicit(s, angle); break;
			case Shot.PARAM:
			case Shot.MANIFOLD: curve(s); break;
			case Shot.DOTS: dots(s); break;
			case Shot.LOCUS: locus(s); break;
			case Shot.REGION: region(s); break;
			case Shot.WEB: web(s); break;
			case Shot.ROLL: roll(s.p1, s.p2); break;
			case Shot.PARRY: recharge = true; break;
		}
	}

	// ------------------------------------------------------------------ collisions along one path

	/** Receives the points of a path one by one and stops it when something is in the way. */
	private final class Tracer
	{
		int team = w.me.team;					// whose shot it currently is; a parry changes that
		World.Unit by = w.me;
		boolean canHitMe;
		int last = -1, folds;
		World.Unit parrier;						// set while the rest of the path is being collected for a parry
		List<double[]> tail;
		double tailLength, cx, cy, dirX, dirY;
		boolean done;
		boolean trial; int good, bad;			// used when a parry tries out directions
		boolean[] struck = new boolean[w.units.length];

		void start(double px, double py) { last = push(px, py, 0, -1); }

		/** Returns false when the path is over. */
		boolean add(double px, double py, double pz, double pw, int tau)
		{
			if(done) return false;
			if(Double.isNaN(px+py+pz+pw) || Double.isInfinite(px+py+pz+pw)) { done = true; return false; }
			if(parrier != null)
			{
				double[] q = tail.isEmpty() ? new double[]{cx, cy} : tail.get(tail.size()-1);
				tailLength += Math.hypot(px-q[0], py-q[1]);
				tail.add(new double[]{px, py, pz, pw});
				return tailLength < 110 && tail.size() < 9000;
			}
			for(World.Unit u : w.units)
			{
				if(!u.shield || u.team == team || used(u) || Math.abs(pz) > SHIELD_HEIGHT || Math.abs(pw) > WALL_W) continue;
				if(Math.hypot(u.x-px, u.y-py) < SHIELD_RADIUS && folds < 8)
				{
					parrier = u; tail = new ArrayList<double[]>(); cx = px; cy = py;
					if(!trial && last >= 0) { dirX = px-x[last]; dirY = py-y[last]; }
					emit(px, py, pz);
					return true;
				}
			}
			boolean edge = !World.inside(px, py);
			boolean solid = Math.abs(pw) < WALL_W && Math.abs(pz) < ROCK_HEIGHT;
			if(edge || (solid && w.blocked(tau > 0 ? w.rockAt(tau) : w.rock, px, py))) { done = true; return false; }
			emit(px, py, pz);
			if(Math.abs(pz) < HIT_HEIGHT && Math.abs(pw) < HIT_HEIGHT) strike(px, py, tau);
			return n < MAX_POINTS;
		}

		private void emit(double px, double py, double pz)
		{
			if(!trial) last = push(px, py, pz, dots ? -1 : last);
		}

		private boolean used(World.Unit u)
		{
			for(Object[] o : usedShields) if(o[0] == u) return true;
			return false;
		}

		private void strike(double px, double py, int tau)
		{
			for(int i=0; i<w.units.length; i++)
			{
				World.Unit u = w.units[i];
				if(struck[i] || (u == w.me && !canHitMe)) continue;
				double ux = u.x, uy = u.y;
				if(tau > 0 && tau < w.turn)
				{
					int[] old = w.history.turns.get(tau-1).get(u.soldier);
					if(old == null) continue;
					ux = w.toX(old[0]); uy = w.toY(old[1]);
				}
				else if(!u.alive) continue;
				double d = Math.hypot(ux-px, uy-py);
				if(!trial && u.team != w.me.team && d < nearest) nearest = d;
				if(d >= World.R) continue;
				struck[i] = true;
				if(trial) { if(u.team == team) bad++; else good++; continue; }
				boolean already = false;
				for(Hit h : hits) if(h.unit == u) already = true;
				if(already) continue;
				Hit h = new Hit();
				h.unit = u; h.by = by; h.step = n-1; h.tau = tau;
				hits.add(h);
			}
		}

		/** Call when no more points are coming. Resolves a pending parry. */
		void finish()
		{
			if(parrier == null || trial) { end(); return; }
			World.Unit p = parrier;
			List<double[]> t = tail;
			usedShields.add(new Object[]{p, n-1});
			// T(p) = c + (I - 2nn')(p - c): mirror the rest of the curve, choosing the mirror that serves the parry best
			double best = -1e9, bestA = 0;
			double natural = Math.atan2(cy-p.y, cx-p.x);
			for(int k=0; k<72; k++)
			{
				double a = natural + ((k+1)/2)*(k%2==0 ? 1 : -1)*Math.PI/72;
				Tracer q = new Tracer();
				q.trial = true; q.team = p.team; q.by = p; q.canHitMe = true; q.folds = folds+1;
				feed(q, t, a);
				double v = q.good*10 - q.bad*25 - k*0.001;
				if(v > best) { best = v; bestA = a; }
			}
			Tracer q = new Tracer();
			q.team = p.team; q.by = p; q.canHitMe = true; q.folds = folds+1; q.last = last;
			feed(q, t, bestA);
			q.finish();
		}

		private void feed(Tracer q, List<double[]> t, double a)
		{
			double nx = Math.cos(a), ny = Math.sin(a);
			for(int i=0; i<t.size(); i++)
			{
				double[] p = t.get(i);
				double dx = p[0]-cx, dy = p[1]-cy, s = 2*(dx*nx+dy*ny);
				if(!q.add(cx+dx-s*nx, cy+dy-s*ny, p[2], p[3], 0)) break;
			}
		}

		private void end()
		{
			if(!trial && last >= 0) ends.add(new double[]{x[last], y[last]});
		}
	}

	// ------------------------------------------------------------------ y = f(x), y' = f(x,y), y'' = f(x,y,y')

	private void explicit(Shot s, double angle)
	{
		final Expr f = s.f;
		int mode = s.kind == Shot.EXPLICIT ? w.mode : Constants.NORMAL_FUNC;
		Tracer t = new Tracer();
		double xs = w.me.x, ys = w.me.y, h = Constants.STEP_SIZE;
		double maxD = res == FINE ? Constants.FUNC_MAX_STEP_DISTANCE_SQUARED : res*res, step = res == FINE ? h : 0.06;
		if(s.kind == Shot.FRACTAL) step = h;
		if(mode == Constants.SND_ODE) fireAngle = angle;
		else
		{
			double a = 0;
			for(int i=0; i<=Constants.MAX_ANGLE_LOOPS; i++)
			{
				double X = xs+(i==0 && mode==Constants.NORMAL_FUNC ? 0 : World.R*Math.cos(a)), Y = ys+World.R*Math.sin(a);
				double na = mode == Constants.NORMAL_FUNC ? Math.atan((value(s, X+h)-value(s, X))/h) : Math.atan(rk4(f, X, Y, h));
				double err = Math.abs(na-a);
				a = na;
				if(err <= Constants.ANGLE_ERROR && i > 0) break;
				if(i == Constants.MAX_ANGLE_LOOPS) unstable = true;
			}
			fireAngle = a;
		}
		double px = xs, py = ys, v = Math.tan(fireAngle);
		if(!Double.isNaN(fireAngle)) { px += World.R*Math.cos(fireAngle); py += World.R*Math.sin(fireAngle); }
		double off = mode == Constants.NORMAL_FUNC ? py - value(s, px) : 0;
		t.start(px, py);
		double limit = 130;
		while(px < limit)
		{
			double d = step, nx, ny, nv = 0;
			while(true)
			{
				nx = px + d;
				if(mode == Constants.NORMAL_FUNC) ny = value(s, nx) + off;
				else if(mode == Constants.FST_ODE)
				{
					ny = py + d*rk4(f, px, py, d);
				}
				else
				{
					double a1 = v, b1 = f.eval(px, py, v);
					double a2 = v+d/2*b1, b2 = f.eval(px+d/2, py+d/2*a1, a2);
					double a3 = v+d/2*b2, b3 = f.eval(px+d/2, py+d/2*a2, a3);
					double a4 = v+d*b3, b4 = f.eval(nx, py+d*a3, a4);
					ny = py + d/6*(a1+2*a2+2*a3+a4); nv = v + d/6*(b1+2*b2+2*b3+b4);
				}
				if(!((nx-px)*(nx-px)+(ny-py)*(ny-py) > maxD)) break;
				if(d <= Constants.FUNC_MIN_X_STEP_DISTANCE) { t.finish(); return; }
				d /= 2;
			}
			px = nx; py = ny; v = nv;
			int tau = 0;
			if(s.kind == Shot.TIME)
			{
				double g = s.tau.eval(px);
				tau = Double.isNaN(g) ? w.turn : (int)Math.max(1, Math.min(w.turn, Math.round(g)));
			}
			if(!t.add(px, py, 0, 0, tau)) break;
		}
		t.finish();
	}

	/** Average slope of y' = f(x,y) over a step of length d. */
	private static double rk4(Expr f, double x, double y, double d)
	{
		double k1 = f.eval(x, y, 0), k2 = f.eval(x+d/2, y+d/2*k1, 0), k3 = f.eval(x+d/2, y+d/2*k2, 0), k4 = f.eval(x+d, y+d*k3, 0);
		return (k1+2*k2+2*k3+k4)/6;
	}

	/** Height of an unobstructed f(x) shot above the given x. */
	static double heightAt(Shot s, World w, double tx)
	{
		double a = 0, h = 0.01;
		for(int i=0; i<12; i++) { double X = w.me.x+World.R*Math.cos(a); a = Math.atan((value(s, X+h)-value(s, X))/h); }
		double x = w.me.x+World.R*Math.cos(a), y = w.me.y+World.R*Math.sin(a);
		return y-value(s, x)+value(s, tx);
	}

	private static double tri(double u) { return 2/Math.PI*Math.asin(Math.sin(u)); }

	/** f(x), plus the creases that k folds of the board put into it. */
	private static double value(Shot s, double x)
	{
		double v = s.f.eval(x);
		if(s.kind != Shot.FRACTAL) return v;
		double amp = 1.1, freq = 0.9;
		for(int i=0; i<(int)s.p1; i++)
		{
			if(s.surface.equals("menger")) { v += amp*tri(freq*x); amp /= 2.4; freq *= 3; }
			else if(s.surface.equals("mandelbox")) { double c = 1.8*Math.sin(freq*x); v += amp*(c > 1 ? 2-c : c < -1 ? -2-c : c); amp /= 1.8; freq *= 2; }
			else { v += amp*Math.sin(freq*x + v*0.35); amp /= 2; freq *= 2.3; }
		}
		return v;
	}

	// ------------------------------------------------------------------ parametric curves and bent boards

	static double[] bend(String surface, double s)
	{
		if(surface.equals("trefoil")) return new double[]{(Math.sin(s)+2*Math.sin(2*s))/3, (Math.cos(s)-2*Math.cos(2*s))/3};
		if(surface.equals("torus")) return new double[]{(1+0.45*Math.cos(3*s))*Math.cos(s)/1.45, (1+0.45*Math.cos(3*s))*Math.sin(s)/1.45};
		if(surface.equals("mobius")) return new double[]{(1+0.6*Math.cos(s/2))*Math.cos(s)/1.6, (1+0.6*Math.cos(s/2))*Math.sin(s)/1.6};
		if(surface.equals("klein")) return new double[]{Math.cos(s), Math.sin(2*s)*Math.cos(s/2)};
		return new double[]{Math.sin(s)*Math.cos(0.7*s), Math.sin(1.3*s)*Math.cos(s)};		// gyroid
	}

	private double[] at(Shot s, double t)
	{
		if(s.kind == Shot.PARAM) return new double[]{s.fx.eval(t), s.fy.eval(t), s.fz == null ? 0 : s.fz.eval(t), s.fw == null ? 0 : s.fw.eval(t)};
		double[] b = bend(s.surface, s.p2*t);
		return new double[]{t + s.p1*b[0], s.f.eval(t) + s.p1*b[1], 0, 0};
	}

	private void curve(Shot s)
	{
		Tracer tr = new Tracer();
		double[] o = at(s, 0);
		double ox = w.me.x-o[0], oy = w.me.y-o[1];
		boolean multi = s.fw != null;
		tr.start(w.me.x, w.me.y);
		double t = 0, max = s.kind == Shot.PARAM ? 10 : 90, d = 0.002;
		double[] p = o;
		double arc = 0;
		while(t < max && arc < MAX_ARC)
		{
			d = Math.min(d*2, s.kind == Shot.PARAM ? 0.01 : 0.05);
			double[] q;
			double dist;
			while(true)
			{
				q = at(s, t+d);
				dist = Math.hypot(q[0]-p[0], q[1]-p[1]);
				double depth = Math.max(Math.abs(q[2]-p[2]), multi ? Math.abs(q[3]-p[3]) : 0);
				if(!(dist > res || depth > 0.3)) break;
				if(d < 1e-7) { tr.finish(); setAngle(); return; }
				d /= 2;
			}
			t += d; arc += dist; p = q;
			if(!tr.add(ox+q[0], oy+q[1], q[2], q[3], 0)) break;
		}
		tr.finish();
		setAngle();
	}

	private void setAngle()
	{
		int k = Math.min(n-1, 6);
		if(k > 0) fireAngle = Math.atan2(y[k]-y[0], x[k]-x[0]);
	}

	private void dots(Shot s)
	{
		dots = true;
		velocity = 22;
		Tracer tr = new Tracer();
		double ox = w.me.x-s.fx.eval(0), oy = w.me.y-s.fy.eval(0);
		tr.start(w.me.x, w.me.y);
		for(int i=1; i<=250; i++)
			if(!tr.add(ox+s.fx.eval(i), oy+s.fy.eval(i), s.fz == null ? 0 : s.fz.eval(i), s.fw == null ? 0 : s.fw.eval(i), 0)) break;
		tr.finish();
		setAngle();
	}

	// ------------------------------------------------------------------ left = right, by marching squares

	private void locus(Shot s)
	{
		final double c = s.fx.eval(w.me.x, w.me.y, 0) - s.fy.eval(w.me.x, w.me.y, 0);
		final double h = 0.25;
		Tracer tr = new Tracer();
		tr.start(w.me.x, w.me.y);
		java.util.HashMap<Long,Double> memo = new java.util.HashMap<Long,Double>();
		int ci = 0, cj = 0, from = -1;
		double px = w.me.x, py = w.me.y, dx = 1, dy = 0.001, arc = 0;
		for(int cell=0; cell<6000 && arc<MAX_ARC; cell++)
		{
			double[] v = new double[4];
			for(int k=0; k<4; k++)
			{
				int i = ci + (k==1||k==2 ? 1 : 0), j = cj + (k>=2 ? 1 : 0);
				long key = ((long)i << 32) ^ (j & 0xffffffffL);
				Double g = memo.get(key);
				if(g == null)
				{
					double X = w.me.x+(i-0.5)*h, Y = w.me.y+(j-0.5)*h;
					g = s.fx.eval(X, Y, 0)-s.fy.eval(X, Y, 0)-c;
					memo.put(key, g);
				}
				v[k] = g;
			}
			// edges: 0 bottom, 1 right, 2 top, 3 left. Where the curve crosses itself, carry straight on.
			int exit = -1;
			double best = -9, qx = 0, qy = 0;
			for(int e=0; e<4; e++)
			{
				if(e == from) continue;
				double a = v[e], b = v[(e+1)%4];
				if((a >= 0) == (b >= 0) || Double.isNaN(a+b)) continue;
				double r = a/(a-b);
				if(Double.isNaN(r)) r = 0.5;
				double x0 = w.me.x+(ci-0.5)*h, y0 = w.me.y+(cj-0.5)*h;
				double ex = e==0 ? x0+r*h : e==1 ? x0+h : e==2 ? x0+h-r*h : x0;
				double ey = e==0 ? y0 : e==1 ? y0+r*h : e==2 ? y0+h : y0+h-r*h;
				double len = Math.hypot(ex-px, ey-py)+1e-9, dot = ((ex-px)*dx+(ey-py)*dy)/len;
				if(dot > best) { best = dot; exit = e; qx = ex; qy = ey; }
			}
			if(exit < 0) break;
			double len = Math.hypot(qx-px, qy-py);
			int k = Math.max(1, (int)Math.ceil(len/res));
			boolean stop = false;
			for(int i=1; i<=k && !stop; i++) stop = !tr.add(px+(qx-px)*i/k, py+(qy-py)*i/k, 0, 0, 0);
			if(stop) break;
			if(len > 1e-6) { dx = 0.4*dx+0.6*(qx-px)/len; dy = 0.4*dy+0.6*(qy-py)/len; }
			arc += len; px = qx; py = qy;
			if(exit == 0) cj--; else if(exit == 1) ci++; else if(exit == 2) cj++; else ci--;
			from = (exit+2)%4;
			if(ci == 0 && cj == 0 && cell > 6) break;		// closed loop
		}
		tr.finish();
		setAngle();
	}

	// ------------------------------------------------------------------ left < right, a shaded area

	private void region(Shot s)
	{
		region = true;
		velocity = 1800;
		final int cs = 2, gw = World.W/cs, gh = World.H/cs, limit = (int)(gw*gh*0.04);
		boolean[] seen = new boolean[gw*gh];
		ArrayDeque<int[]> q = new ArrayDeque<int[]>();
		int sx = (int)(w.px(w.me.x)/cs), sy = (int)(w.py(w.me.y)/cs);
		q.add(new int[]{sx, sy});
		seen[sy*gw+sx] = true;
		int[] order = new int[limit+1];
		int count = 0;
		while(!q.isEmpty())
		{
			int[] c = q.poll();
			double X = w.toX(c[0]*cs+1), Y = w.toY(c[1]*cs+1);
			if(!(s.fx.eval(X, Y, 0) < s.fy.eval(X, Y, 0))) continue;
			if(w.blocked(X, Y) || count >= limit) { valid = false; break; }
			order[count++] = c[1]*gw+c[0];
			for(int k=0; k<4; k++)
			{
				int i = c[0]+(k==0?1:k==1?-1:0), j = c[1]+(k==2?1:k==3?-1:0);
				if(i < 0 || j < 0 || i >= gw || j >= gh) continue;		// the board's edge simply cuts the region
				if(!seen[j*gw+i]) { seen[j*gw+i] = true; q.add(new int[]{i, j}); }
			}
		}
		if(count == 0) valid = false;
		if(!valid) { n = 0; push(w.me.x, w.me.y, 0, -1); return; }
		Arrays.fill(seen, false);
		for(int i=0; i<count; i++)
		{
			int cx = order[i]%gw, cy = order[i]/gw;
			push(w.toX(cx*cs+1), w.toY(cy*cs+1), 0, -1);
			for(World.Unit u : w.units)
			{
				if(!u.alive || u == w.me) continue;
				double d = Math.hypot(u.x-x[n-1], u.y-y[n-1]);
				if(u.team != w.me.team && d < nearest) nearest = d;
				if((int)(w.px(u.x)/cs) != cx || (int)(w.py(u.y)/cs) != cy) continue;
				if(u.shield && u.team != w.me.team) { usedShields.add(new Object[]{u, n-1}); continue; }
				Hit h = new Hit(); h.unit = u; h.by = w.me; h.step = n-1; hits.add(h);
			}
		}
	}

	// ------------------------------------------------------------------ branching network

	private void web(Shot s)
	{
		double[] first = s.edges.get(0);
		double ox = w.me.x-first[0], oy = w.me.y-first[1];
		List<double[]> edges = new ArrayList<double[]>();
		for(double[] e : s.edges) edges.add(new double[]{e[0]+ox, e[1]+oy, e[2]+ox, e[3]+oy});
		boolean[] used = new boolean[edges.size()];
		List<double[]> active = new ArrayList<double[]>();		// x, y, targetX, targetY, last point
		List<Tracer> tracers = new ArrayList<Tracer>();
		int root = push(w.me.x, w.me.y, 0, -1);
		grow(edges, used, active, tracers, w.me.x, w.me.y, root);
		while(!active.isEmpty() && n < MAX_POINTS-200)
		{
			for(int i=0; i<active.size(); i++)
			{
				double[] a = active.get(i);
				Tracer t = tracers.get(i);
				double dx = a[2]-a[0], dy = a[3]-a[1], d = Math.hypot(dx, dy);
				boolean arrive = d <= res;
				double nx = arrive ? a[2] : a[0]+dx/d*res, ny = arrive ? a[3] : a[1]+dy/d*res;
				boolean ok = t.add(nx, ny, 0, 0, 0);
				if(t.parrier != null) { usedShields.add(new Object[]{t.parrier, n-1}); t.parrier = null; ok = false; }	// the shield cuts the strand
				if(!ok) { t.end(); active.remove(i); tracers.remove(i); i--; continue; }
				a[0] = nx; a[1] = ny;
				if(arrive)
				{
					active.remove(i); tracers.remove(i); i--;
					int before = active.size();
					grow(edges, used, active, tracers, nx, ny, t.last);
					if(active.size() == before) t.end();
				}
			}
		}
		fireAngle = Math.atan2(first[3]-first[1], first[2]-first[0]);
	}

	private void grow(List<double[]> edges, boolean[] used, List<double[]> active, List<Tracer> tracers, double px, double py, int from)
	{
		for(int i=0; i<used.length; i++)
		{
			if(used[i]) continue;
			double[] e = edges.get(i);
			boolean a = Math.hypot(e[0]-px, e[1]-py) < 0.02, b = Math.hypot(e[2]-px, e[3]-py) < 0.02;
			if(!a && !b) continue;
			used[i] = true;
			active.add(a ? new double[]{px, py, e[2], e[3]} : new double[]{px, py, e[0], e[1]});
			Tracer t = new Tracer();
			t.last = from;
			tracers.add(t);
		}
	}

	// ------------------------------------------------------------------ the soldier as a billiard ball

	private void roll(double angle, double power)
	{
		velocity = 400;
		fireAngle = Math.atan2(StrictMath.sin(angle), StrictMath.cos(angle));
		final int steps = (int)(2400*power), slow = Math.min(700, steps/2), r = Constants.SOLDIER_RADIUS;
		List<World.Unit> us = new ArrayList<World.Unit>();
		for(World.Unit u : w.units) if(u.alive) us.add(u);
		int m = us.size(), me = us.indexOf(w.me);
		double[] bx = new double[m], by = new double[m], vx = new double[m], vy = new double[m];
		boolean[] dead = new boolean[m], moved = new boolean[m];
		float[][][] track = new float[m][][];
		int[] deadAt = new int[m];
		World.Unit[] pusher = new World.Unit[m];
		for(int i=0; i<m; i++) { bx[i] = us.get(i).x/World.G; by[i] = us.get(i).y/World.G; }
		vx[me] = 1.5*StrictMath.cos(angle); vy[me] = 1.5*StrictMath.sin(angle);
		moved[me] = true; track[me] = new float[steps][];
		int k = 0;
		for(; k<steps; k++)
		{
			double f = k > steps-slow ? (steps-k)/(double)slow : 1;
			boolean any = false;
			for(int i=0; i<m; i++)
			{
				if(!moved[i]) continue;
				if(!dead[i])
				{
					any = true;
					bx[i] += vx[i]*f; by[i] += vy[i]*f;
					double lx = World.W/2-r-1, ly = World.H/2-r-1;
					if(bx[i] > lx) { bx[i] = lx; vx[i] = -Math.abs(vx[i]); }
					if(bx[i] < -lx) { bx[i] = -lx; vx[i] = Math.abs(vx[i]); }
					if(by[i] > ly) { by[i] = ly; vy[i] = -Math.abs(vy[i]); }
					if(by[i] < -ly) { by[i] = -ly; vy[i] = Math.abs(vy[i]); }
					for(int q=0; q<9 && !dead[i]; q++)
					{
						double ax = q==8 ? 0 : RIM[q][0]*(r-1), ay = q==8 ? 0 : RIM[q][1]*(r-1);
						if(w.blocked((bx[i]+ax)*World.G, (by[i]+ay)*World.G)) { dead[i] = true; deadAt[i] = k; }
					}
				}
				track[i][k] = new float[]{(float)w.px(bx[i]*World.G), (float)w.py(by[i]*World.G)};
			}
			if(!any) { k++; break; }
			for(int i=0; i<m; i++) for(int j=i+1; j<m; j++)
			{
				if(dead[i] || dead[j] || (!moved[i] && !moved[j])) continue;
				double dx = bx[j]-bx[i], dy = by[j]-by[i], d = dx*dx+dy*dy;
				if(d >= 4*r*r || d == 0) continue;
				d = Math.sqrt(d); dx /= d; dy /= d;
				double rel = (vx[i]-vx[j])*dx+(vy[i]-vy[j])*dy;
				if(rel <= 0) continue;
				vx[i] -= rel*dx; vy[i] -= rel*dy; vx[j] += rel*dx; vy[j] += rel*dy;
				for(int o : new int[]{i, j})
					if(!moved[o])
					{
						moved[o] = true; track[o] = new float[steps][];
						float[] p0 = {(float)w.px(bx[o]*World.G), (float)w.py(by[o]*World.G)};
						for(int q=0; q<=k; q++) track[o][q] = p0;
					}
			}
			push(bx[me]*World.G, by[me]*World.G, 0, n-1);
		}
		if(n == 0) push(w.me.x, w.me.y, 0, -1);
		while(n < k) push(x[n-1], y[n-1], 0, n-1);
		for(int i=0; i<m; i++)
		{
			World.Unit u = us.get(i);
			if(moved[i]) { movers.add(u); moves.add(track[i]); }
			if(dead[i]) { Hit h = new Hit(); h.unit = u; h.by = w.me; h.step = Math.min(deadAt[i], n-1); hits.add(h); }
			else if(u.team != w.me.team) for(int q=0; q<n; q+=8) nearest = Math.min(nearest, Math.hypot(x[q]-u.x, y[q]-u.y));
		}
		Collections.sort(hits, new Comparator<Hit>() { public int compare(Hit a, Hit b) { return a.step-b.step; } });
	}

	private static final double[][] RIM = {{1,0},{0.7071,0.7071},{0,1},{-0.7071,0.7071},{-1,0},{-0.7071,-0.7071},{0,-1},{0.7071,-0.7071}};
}
