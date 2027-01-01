package Graphwar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Bots that fire ordinary y = f(x) equations (and Parametric, their cousin). */
final class Brains
{
	private Brains() { }

	/** Multi-objective genetic algorithm: hits, sine wiggles, distance travelled and close obstacle skims. */
	static final class Trickshot extends Brain
	{
		private double[] obj;

		private double[] measure(Flight f)
		{
			int turns = 0; double skim = 0, last = 0;
			for(int i=4; i<f.n; i+=4)
			{
				double d = f.y[i]-f.y[i-4];
				if(d*last < 0) turns++;
				if(d != 0) last = d;
				double c = w.clearance(f.x[i], f.y[i]);
				if(c < 0.9 && c > 0) skim += 1;
			}
			return new double[]{turns, f.length, Math.min(40, skim*400/Math.max(100, f.n))};
		}

		double style(Flight f)
		{
			double[] m = measure(f);
			return 25*Math.min(14, m[0]) + 3*Math.min(90, m[1]) + 5*m[2];
		}

		double score(Flight f) { double v = super.score(f); double[] m = measure(f); obj = new double[]{v, m[0], m[1], m[2]}; return v; }

		private String write(double[] g)
		{
			World.Unit t = foes.get((int)Math.abs(g[0]) % foes.size());
			String s = num(g[1]) + "*sin(" + num(g[2]) + "*x+" + num(g[3]) + ")+" + num(g[4]) + "*sin(" + num(g[5]) + "*x+" + num(g[6]) + ")";
			if(Math.abs(g[7]) > 0.5) s += "+" + bump(g[7], g[8], 1.5+Math.abs(g[9]));
			return aim(s, t, 0);
		}

		private double[] fresh()
		{
			return new double[]{r.nextInt(64), gauss(1.5), between(0.4, 3), between(0, 6.28), gauss(2.5), between(0.1, 1), between(0, 6.28),
								gauss(3), between(me.x, 24), gauss(3)};
		}

		void search()
		{
			final int N = 50;
			List<double[]> pop = new ArrayList<double[]>();
			List<double[]> fit = new ArrayList<double[]>();
			while(pop.size() < N) { double[] g = fresh(); pop.add(g); attempt(write(g)); fit.add(obj == null ? new double[]{-1e9,0,0,0} : obj); }
			while(!timeUp())
			{
				for(int i=0; i<N; i++)
				{
					double[] a = pop.get(tournament(fit)), b = pop.get(tournament(fit)), c = a.clone();
					for(int j=0; j<c.length; j++)
					{
						if(r.nextInt(3) == 0) c[j] = b[j];
						if(j > 0 && r.nextInt(4) == 0) c[j] += gauss(0.25*(1+Math.abs(c[j])));
					}
					if(r.nextInt(12) == 0) c = fresh();
					obj = null;
					attempt(write(c));
					pop.add(c); fit.add(obj == null ? new double[]{-1e9,0,0,0} : obj);
					if(timeUp()) return;
				}
				// keep the least dominated half
				final int[] rank = new int[pop.size()];
				Integer[] order = new Integer[pop.size()];
				for(int i=0; i<rank.length; i++)
				{
					order[i] = i;
					for(int j=0; j<rank.length; j++) if(dominates(fit.get(j), fit.get(i))) rank[i]++;
				}
				final List<double[]> ff = fit;
				Arrays.sort(order, new Comparator<Integer>() { public int compare(Integer a, Integer b)
				{ return rank[a] != rank[b] ? rank[a]-rank[b] : Double.compare(ff.get(b)[0], ff.get(a)[0]); } });
				List<double[]> np = new ArrayList<double[]>(), nf = new ArrayList<double[]>();
				for(int i=0; i<N; i++) { np.add(pop.get(order[i])); nf.add(fit.get(order[i])); }
				pop = np; fit = nf;
			}
		}

		private boolean dominates(double[] a, double[] b)
		{
			boolean more = false;
			for(int i=0; i<a.length; i++) { if(a[i] < b[i]) return false; if(a[i] > b[i]) more = true; }
			return more;
		}

		private int tournament(List<double[]> fit)
		{
			int b = r.nextInt(fit.size());
			for(int i=0; i<2; i++) { int c = r.nextInt(fit.size()); if(fit.get(c)[0] > fit.get(b)[0]) b = c; }
			return b;
		}
	}

	/** NEAT: evolves the wiring as well as the weights of small equation networks, in protected species. */
	static final class Evolution extends Brain
	{
		private int innovations = 100;
		private final java.util.Map<String,Integer> known = new java.util.HashMap<String,Integer>();

		private final class Gene { int from, to, id; double weight; boolean on = true; }

		private final class Genome
		{
			List<Integer> nodes = new ArrayList<Integer>();		// hidden node ids
			java.util.Map<Integer,double[]> info = new java.util.HashMap<Integer,double[]>();	// depth, activation
			List<Gene> genes = new ArrayList<Gene>();
			int target; double fit, shared;

			Genome copy()
			{
				Genome c = new Genome();
				c.nodes.addAll(nodes); c.info.putAll(info); c.target = target;
				for(Gene g : genes) { Gene h = new Gene(); h.from = g.from; h.to = g.to; h.id = g.id; h.weight = g.weight; h.on = g.on; c.genes.add(h); }
				return c;
			}
			double depth(int n) { return n == 0 || n == 1 ? 0 : n == 2 ? 1 : info.get(n)[0]; }
			Gene link(int a, int b, double wt)
			{
				for(Gene g : genes) if(g.from == a && g.to == b) { g.on = true; return g; }
				String k = a + ">" + b;
				if(!known.containsKey(k)) known.put(k, innovations++);
				Gene g = new Gene(); g.from = a; g.to = b; g.id = known.get(k); g.weight = wt;
				genes.add(g);
				return g;
			}
			String expr(int node)
			{
				if(node == 0) return "x/10";
				String s = "";
				for(Gene g : genes) if(g.on && g.to == node)
					s = sum(s, g.from == 1 ? num(g.weight) : num(g.weight) + "*" + (g.from == 0 ? "x/10" : expr(g.from)));
				if(node == 2) return s;
				if(s.isEmpty()) s = "0";
				int act = (int)info.get(node)[1];
				return act == 0 ? "sin(" + s + ")" : act == 1 ? "e^(-(" + s + ")^2)" : "(1/(1+e^(-(" + s + "))))";
			}
		}

		private Genome seed()
		{
			Genome g = new Genome();
			g.target = r.nextInt(foes.size());
			g.link(0, 2, 0);
			addNode(g); 
			return g;
		}

		private void addNode(Genome g)
		{
			if(g.nodes.size() >= 7) return;
			Gene s = g.genes.get(r.nextInt(g.genes.size()));
			double d = (g.depth(s.from)+g.depth(s.to))/2;
			int id = 10*s.id + g.nodes.size() + 3;
			if(g.info.containsKey(id)) return;
			g.nodes.add(id);
			g.info.put(id, new double[]{d, r.nextInt(3)});
			g.link(s.from, id, gauss(5)); g.link(id, s.to, gauss(4));
			g.link(1, id, gauss(3));
		}

		private void mutate(Genome g)
		{
			for(Gene e : g.genes)
			{
				if(r.nextInt(3) == 0) e.weight += gauss(0.15*(1+Math.abs(e.weight)));
				if(r.nextInt(25) == 0) e.weight = gauss(5);
			}
			if(r.nextInt(12) == 0) addNode(g);
			if(r.nextInt(9) == 0 && !g.nodes.isEmpty())
			{
				int a = r.nextBoolean() ? r.nextInt(2) : g.nodes.get(r.nextInt(g.nodes.size())), b = r.nextBoolean() ? 2 : g.nodes.get(r.nextInt(g.nodes.size()));
				if(g.depth(a) < g.depth(b)) g.link(a, b, gauss(3));
			}
			if(r.nextInt(30) == 0) g.genes.get(r.nextInt(g.genes.size())).on ^= true;
			if(r.nextInt(15) == 0) g.target = r.nextInt(foes.size());
		}

		private Genome cross(Genome a, Genome b)		// a is the fitter parent
		{
			Genome c = a.copy();
			for(Gene g : c.genes) for(Gene h : b.genes) if(g.id == h.id && r.nextBoolean()) g.weight = h.weight;
			return c;
		}

		private double distance(Genome a, Genome b)
		{
			int same = 0; double diff = 0;
			for(Gene g : a.genes) for(Gene h : b.genes) if(g.id == h.id) { same++; diff += Math.abs(g.weight-h.weight); }
			return (a.genes.size()+b.genes.size()-2*same)/(double)Math.max(a.genes.size(), b.genes.size()) + (same == 0 ? 0 : 0.1*diff/same) + (a.target == b.target ? 0 : 0.5);
		}

		private void rate(Genome g)
		{
			String s = g.expr(2);
			g.fit = s.length() > 1500 ? 0 : Math.max(1, 700+attempt(aim(s, foes.get(g.target % foes.size()), 0)));
		}

		void search()
		{
			final int N = 50;
			List<Genome> pop = new ArrayList<Genome>();
			while(pop.size() < N && !timeUp()) { Genome g = seed(); rate(g); pop.add(g); }
			while(!timeUp() && !perfect())
			{
				for(Genome a : pop)
				{
					int mates = 0;
					for(Genome b : pop) if(distance(a, b) < 1) mates++;
					a.shared = a.fit/Math.max(1, mates);
				}
				Collections.sort(pop, new Comparator<Genome>() { public int compare(Genome a, Genome b) { return Double.compare(b.shared, a.shared); } });
				List<Genome> next = new ArrayList<Genome>(pop.subList(0, 8));
				while(next.size() < N && !timeUp() && !perfect())
				{
					Genome a = pop.get((int)(N/2*r.nextDouble()*r.nextDouble())), b = pop.get(r.nextInt(N/2));
					Genome c = r.nextInt(4) == 0 ? a.copy() : a.fit >= b.fit ? cross(a, b) : cross(b, a);
					mutate(c); rate(c);
					next.add(c);
				}
				pop = next;
			}
		}
	}

	/** Evolves x(t) and y(t) separately, so a shot can turn back and take enemies from behind. */
	static final class Parametric extends Brain
	{
		double style(Flight f)
		{
			int back = 0;
			for(int i=10; i<f.n; i+=10) if(f.x[i] < f.x[i-10]-0.01) back++;
			return Math.min(200, back*3);
		}

		private final class Genes { int[] order; double[] x, y; double fit; }

		private static final double T = 2.5;

		private String axis(double[] a, double from, double[] to)
		{
			// waves + the polynomial that makes the curve meet each target at t = T, 2T, ...
			String s = num(a[0]) + "*sin(" + num(a[1]) + "*t)+" + num(a[2]) + "*cos(" + num(a[3]) + "*t)";
			double[] q = new double[to.length];
			for(int i=0; i<q.length; i++)
			{
				double t = T*(i+1);
				q[i] = (to[i]-from - a[0]*Math.sin(a[1]*t) - a[2]*(Math.cos(a[3]*t)-1))/t;
			}
			for(int k=1; k<q.length; k++) for(int i=q.length-1; i>=k; i--) q[i] = (q[i]-q[i-1])/(T*k);
			String p = num(q[0]) + "*t", f = "t";
			for(int i=1; i<q.length; i++) { f += "*(t-" + num(T*i) + ")"; p += "+" + num(q[i]) + "*" + f; }
			return p + "+" + s;
		}

		private String write(Genes g)
		{
			double[] tx = new double[g.order.length], ty = new double[tx.length];
			for(int i=0; i<tx.length; i++) { World.Unit u = foes.get(g.order[i]); tx[i] = u.x; ty[i] = u.y; }
			return "x(t)=" + axis(g.x, me.x, tx) + "; y(t)=" + axis(g.y, me.y, ty);
		}

		private double[] waves() { return new double[]{gauss(2.5), between(0.4, 4), gauss(2.5), between(0.4, 4)}; }

		private int[] order()
		{
			List<Integer> l = new ArrayList<Integer>();
			for(int i=0; i<foes.size(); i++) l.add(i);
			Collections.shuffle(l, r);
			int[] o = new int[1+r.nextInt(Math.min(3, Math.min(maxTargets, foes.size())))];
			for(int i=0; i<o.length; i++) o[i] = l.get(i);
			return o;
		}

		void search()
		{
			final int N = 40;
			List<Genes> pop = new ArrayList<Genes>();
			for(int i=0; i<N && !timeUp(); i++) { Genes g = new Genes(); g.order = order(); g.x = waves(); g.y = waves(); g.fit = attempt(write(g)); pop.add(g); }
			while(!timeUp() && !(perfect() && tries > 600))
			{
				Genes a = pop.get(r.nextInt(N)), b = pop.get(r.nextInt(N)), c = new Genes();
				if(b.fit > a.fit) { Genes t = a; a = b; b = t; }
				c.order = a.order; c.x = a.x.clone(); c.y = (r.nextInt(3) == 0 ? b : a).y.clone();		// x from one parent, y maybe from the other
				if(r.nextInt(8) == 0) c.order = order();
				if(r.nextInt(8) == 0) c.x = waves();
				if(r.nextInt(8) == 0) c.y = waves();
				for(int j=0; j<4; j++) { if(r.nextBoolean()) c.x[j] += gauss(0.3); if(r.nextBoolean()) c.y[j] += gauss(0.3); }
				c.fit = attempt(write(c));
				int worst = r.nextInt(N);
				for(int i=0; i<4; i++) { int q = r.nextInt(N); if(pop.get(q).fit < pop.get(worst).fit) worst = q; }
				if(c.fit > pop.get(worst).fit) pop.set(worst, c);
			}
		}
	}

	/** Monte Carlo: a pool of random multi-hinge lightning bolts, the fittest one is fired. */
	static final class ZigZag extends Brain
	{
		void search()
		{
			while(!timeUp() && !(perfect() && tries > 150))
			{
				List<double[]> p = new ArrayList<double[]>();
				p.add(new double[]{me.x, me.y});
				List<World.Unit> through = ahead();
				if(through.isEmpty()) { attempt("x"); continue; }
				Collections.shuffle(through, r);
				int k = 1 + r.nextInt(Math.min(maxTargets, through.size()));
				double far = -99;
				for(int i=0; i<k; i++) { p.add(new double[]{through.get(i).x, through.get(i).y}); far = Math.max(far, through.get(i).x); }
				for(int i=r.nextInt(5); i>0; i--) p.add(new double[]{between(me.x+0.6, far), between(-14, 14)});
				String s = line(p);
				if(s != null) attempt(s);
			}
		}

		static String line(List<double[]> p)
		{
			Collections.sort(p, new Comparator<double[]>() { public int compare(double[] a, double[] b) { return Double.compare(a[0], b[0]); } });
			double[] x = new double[p.size()], y = new double[p.size()];
			for(int i=0; i<x.length; i++)
			{
				x[i] = p.get(i)[0]; y[i] = p.get(i)[1];
				if(i > 0 && x[i]-x[i-1] < 0.02) return null;
			}
			return x.length < 2 ? null : hinges(x, y, "x");
		}
	}

	/** Gradient descent: slides the curve out of the rocks until the way to the target is free. */
	static class Gradient extends Brain
	{
		static final int K = 7, SAMPLES = 90;

		void search()
		{
			while(!timeUp() && !perfect())
			{
				World.Unit t = pick();
				double L = Math.max(1, t.x-me.x), m = (t.y-me.y)/L;
				double[] a = new double[K], g1 = new double[K], g2 = new double[K];
				for(int k=0; k<K; k++) a[k] = gauss(3.0/(k+1));
				for(int it=1; it<=90 && !timeUp(); it++)
				{
					double[] grad = new double[K];
					double loss = 0;
					for(int i=1; i<SAMPLES; i++)
					{
						double u = i/(double)SAMPLES, x = me.x+u*L, y = me.y+m*(x-me.x);
						for(int k=0; k<K; k++) y += a[k]*Math.sin((k+1)*Math.PI*u);
						double dy = push(x, y);
						loss += Math.abs(dy);
						for(int k=0; k<K; k++) grad[k] += dy*Math.sin((k+1)*Math.PI*u);
					}
					if(loss == 0 || it%30 == 0)
					{
						String s = "";
						for(int k=0; k<K; k++) s = sum(s, num(a[k]) + "*sin(" + num((k+1)*Math.PI/L) + "*" + shift("x", me.x) + ")");
						attempt(aim(s, t));
						if(loss == 0) break;
					}
					for(int k=0; k<K; k++)
					{
						double g = grad[k]+0.01*(k+1)*a[k];
						g1[k] = 0.9*g1[k]+0.1*g; g2[k] = 0.99*g2[k]+0.01*g*g;
						a[k] -= 0.25*(g1[k]/(1-Math.pow(0.9, it)))/(Math.sqrt(g2[k]/(1-Math.pow(0.99, it)))+1e-6);
					}
				}
			}
		}

		/** Slope of the loss in y: zero in the open, pointing out of (or away from) a rock or the board's edge. */
		double push(double x, double y)
		{
			if(y > World.YMAX-0.4) return 1+y-World.YMAX;
			if(y < -World.YMAX+0.4) return -1+y+World.YMAX;
			if(w.clearance(x, y) > 0.35) return 0;
			double up = 0.1, down = 0.1;
			while(up < 12 && y+up < World.YMAX && w.clearance(x, y+up) <= 0.4) up += 0.15;
			while(down < 12 && y-down > -World.YMAX && w.clearance(x, y-down) <= 0.4) down += 0.15;
			if(y+up >= World.YMAX) up = 99;
			if(y-down <= -World.YMAX) down = 99;
			return up < down ? -Math.min(3, 0.3+up) : Math.min(3, 0.3+down);
		}
	}

	/** Trains a small neural network from scratch every turn. The enemies are its training data. */
	static final class Neural extends Gradient
	{
		void search()
		{
			final int H = 7;
			while(!timeUp() && !perfect())
			{
				List<World.Unit> all = ahead(), data = new ArrayList<World.Unit>();
				if(all.isEmpty()) { attempt("x"); continue; }
				Collections.shuffle(all, r);
				for(World.Unit u : all)
				{
					boolean clash = data.size() >= 1+r.nextInt(maxTargets);
					for(World.Unit v : data) if(Math.abs(u.x-v.x) < 1.2) clash = true;
					if(!clash) data.add(u);
				}
				double far = 0;
				for(World.Unit u : data) far = Math.max(far, u.x);
				// y = sum v*sigmoid(a*x+b) + c
				double[] p = new double[3*H+1], m1 = new double[p.length], m2 = new double[p.length];
				for(int i=0; i<H; i++) { p[3*i] = gauss(4); p[3*i+1] = gauss(0.9); p[3*i+2] = -p[3*i+1]*between(me.x, far); }
				for(int it=1; it<=700 && !timeUp(); it++)
				{
					double[] g = new double[p.length];
					back(p, g, me.x, me.y, 2, H);
					for(World.Unit u : data) back(p, g, u.x, u.y, 2, H);
					double rocks = 0;
					if(it > 120) for(int i=0; i<12; i++)
					{
						double x = between(me.x+0.3, far), y = net(p, x, H), d = push(x, y);
						rocks += Math.abs(d);
						if(d != 0) back(p, g, x, y-d, 0.6, H);
					}
					for(int k=0; k<p.length; k++)
					{
						m1[k] = 0.9*m1[k]+0.1*g[k]; m2[k] = 0.99*m2[k]+0.01*g[k]*g[k];
						p[k] -= 0.06*(m1[k]/(1-Math.pow(0.9, it)))/(Math.sqrt(m2[k]/(1-Math.pow(0.99, it)))+1e-6);
					}
					if(it%70 == 0 && it > 150)
					{
						String s = "";
						for(int i=0; i<H; i++) s = sum(s, num(p[3*i]) + "/(1+e^(-(" + num(p[3*i+1]) + "*x+" + num(p[3*i+2]) + ")))");
						attempt(s);
						attempt(aim(s, data.get(r.nextInt(data.size())), 0));
						if(perfect()) return;
					}
				}
			}
		}

		private static double net(double[] p, double x, int H)
		{
			double y = p[3*H];
			for(int i=0; i<H; i++) y += p[3*i]/(1+Math.exp(-(p[3*i+1]*x+p[3*i+2])));
			return y;
		}

		private static void back(double[] p, double[] g, double x, double y, double weight, int H)
		{
			double e = weight*(net(p, x, H)-y);
			g[3*H] += e;
			for(int i=0; i<H; i++)
			{
				double s = 1/(1+Math.exp(-(p[3*i+1]*x+p[3*i+2]))), d = e*p[3*i]*s*(1-s);
				g[3*i] += e*s; g[3*i+1] += d*x; g[3*i+2] += d;
			}
		}
	}

	/** Takes a staircase, transforms it with an FFT and keeps the first harmonics: steps with Gibbs overshoot spikes. */
	static final class Gibbs extends Brain
	{
		void search()
		{
			while(!timeUp() && !perfect())
			{
				final World.Unit t = pick();
				final int steps = 2+r.nextInt(3), harmonics = 5+r.nextInt(6);
				double[] g = new double[2*steps], s = new double[2*steps];
				for(int i=0; i<steps; i++) { g[2*i] = between(0, 1); g[2*i+1] = gauss(5); s[2*i] = 0.08; s[2*i+1] = 1.5; }
				climb(new Writer() { public String write(double[] v) { return stairs(v, harmonics, t); } }, g, s, 50, true);
			}
		}

		private String stairs(double[] g, int harmonics, World.Unit t)
		{
			final int N = 128;
			double L = 26-me.x;
			double[] re = new double[N], im = new double[N];
			for(int i=0; i<N; i++) for(int k=0; k<g.length; k+=2) if(i/(double)N > Math.abs(g[k])%1) re[i] += g[k+1];
			fft(re, im);
			String s = "", u = num(2*Math.PI/L) + "*" + shift("x", me.x);
			for(int k=1; k<=harmonics; k++)
			{
				double a = 2*re[k]/N, b = -2*im[k]/N, amp = Math.hypot(a, b);
				if(amp > 0.005) s = sum(s, num(amp) + "*sin(" + k + "*" + u + "+" + num(Math.atan2(a, b)) + ")");
			}
			return aim(s, t);
		}

		static void fft(double[] re, double[] im)
		{
			int n = re.length;
			for(int i=1, j=0; i<n; i++)
			{
				int bit = n >> 1;
				for(; (j & bit) != 0; bit >>= 1) j ^= bit;
				j ^= bit;
				if(i < j) { double q = re[i]; re[i] = re[j]; re[j] = q; q = im[i]; im[i] = im[j]; im[j] = q; }
			}
			for(int len=2; len<=n; len<<=1)
				for(int i=0; i<n; i+=len) for(int k=0; k<len/2; k++)
				{
					double a = -2*Math.PI*k/len, c = Math.cos(a), s = Math.sin(a);
					double x = re[i+k+len/2]*c-im[i+k+len/2]*s, y = re[i+k+len/2]*s+im[i+k+len/2]*c;
					re[i+k+len/2] = re[i+k]-x; im[i+k+len/2] = im[i+k]-y;
					re[i+k] += x; im[i+k] += y;
				}
		}
	}

	/** Simulated annealing: wild guesses first, then cooling down, with reheats when stuck behind a rock. */
	static final class Annealing extends Brain
	{
		private String write(double[] g, World.Unit t)
		{
			String s = "";
			for(int i=0; i<9; i+=3) s = sum(s, num(g[i]) + "/(1+(" + shift("x", g[i+1]) + "/" + num(0.7+Math.abs(g[i+2])) + ")^2)");
			return aim(s, t, 0);
		}

		void search()
		{
			while(!timeUp() && !perfect())
			{
				World.Unit t = pick();
				double[] g = new double[9];
				for(int i=0; i<9; i+=3) { g[i] = gauss(6); g[i+1] = between(me.x, t.x); g[i+2] = gauss(2); }
				double e = attempt(write(g, t)), temp = 120, hold = e;
				int stuck = 0, reheats = 0;
				while(!timeUp() && !perfect() && reheats < 3)
				{
					double[] c = g.clone();
					int i = r.nextInt(9);
					c[i] += gauss((i%3 == 2 ? 1 : 2.5)*(0.15+temp/120));
					double v = attempt(write(c, t));
					if(v > e || r.nextDouble() < Math.exp((v-e)/temp)) { g = c; e = v; }
					if(e > hold) { hold = e; stuck = 0; } else stuck++;
					temp = Math.max(1, temp*0.965);
					if(stuck > 110) { temp = 120; stuck = 0; reheats++; }
				}
			}
		}
	}

	/** A flock of curves: particle swarm optimisation steered by separation, alignment and cohesion. */
	static final class Swarm extends Brain
	{
		static final int D = 6;

		private String write(double[] p, World.Unit t)
		{
			String s = "";
			double gap = (t.x-me.x)/(D+1);
			for(int i=0; i<D; i++) s = sum(s, bump(p[i], me.x+gap*(i+1), Math.max(0.5, gap*0.8)));
			return aim(s, t, 0);
		}

		void search()
		{
			final int N = 24;
			while(!timeUp() && !perfect())
			{
				World.Unit t = pick();
				double[][] x = new double[N][D], v = new double[N][D], pb = new double[N][];
				double[] pf = new double[N], gb = null;
				double gf = -1e18;
				for(int i=0; i<N; i++) for(int d=0; d<D; d++) { x[i][d] = gauss(4); v[i][d] = gauss(1); }
				Arrays.fill(pf, -1e18);
				for(int round=0; round<14 && !timeUp() && !perfect(); round++)
				{
					for(int i=0; i<N && !timeUp(); i++)
					{
						double f = attempt(write(x[i], t));
						if(f > pf[i]) { pf[i] = f; pb[i] = x[i].clone(); }
						if(f > gf) { gf = f; gb = x[i].clone(); }
					}
					for(int i=0; i<N; i++)
					{
						double[] mid = new double[D], vel = new double[D], away = new double[D];
						int near = 0;
						for(int j=0; j<N; j++)
						{
							double dist = 0;
							for(int d=0; d<D; d++) dist += (x[i][d]-x[j][d])*(x[i][d]-x[j][d]);
							if(j == i || dist > 60) continue;
							near++;
							for(int d=0; d<D; d++) { mid[d] += x[j][d]; vel[d] += v[j][d]; if(dist < 6) away[d] += (x[i][d]-x[j][d])/(dist+0.5); }
						}
						for(int d=0; d<D; d++)
						{
							double a = 0.7*v[i][d] + 1.3*r.nextDouble()*((pb[i] == null ? x[i] : pb[i])[d]-x[i][d]) + 1.1*r.nextDouble()*((gb == null ? x[i] : gb)[d]-x[i][d]) + 0.5*away[d];
							if(near > 0) a += 0.05*(mid[d]/near-x[i][d]) + 0.1*(vel[d]/near-v[i][d]);
							v[i][d] = Math.max(-5, Math.min(5, a));
							x[i][d] += v[i][d];
						}
					}
				}
			}
		}
	}

	/** Shoots the dirt until it is its team's last soldier. Then one zigzag through everybody. */
	static final class Peace extends Brain
	{
		void search()
		{
			boolean patient = w.turn - w.history.lastDeathTurn < 60;	// otherwise two pacifists would never finish
			if(!friends.isEmpty() && patient)
			{
				String calm = null;
				for(String s : new String[]{"(-300)*x", "(-90)*x", "300*x", "90*x"})
				{
					bestScore = -1e18; attempt(s);
					if(bestFlight != null && bestFlight.hits.isEmpty() && bestFlight.usedShields.isEmpty()) { calm = s; break; }
				}
				if(calm != null) { bestScore = 1; return; }
				bestScore = -1e18;
				return;
			}
			for(double margin : new double[]{0.45, 0.3, 0.2, 0.12, 0.6})
			{
				for(int i=0; i<6 && !timeUp(); i++)
				{
					List<double[]> p = plan(margin);
					if(p != null) { String s = ZigZag.line(p); if(s != null) attempt(s); }
					int k = 0;
					if(bestFlight != null) for(Flight.Hit h : bestFlight.hits) if(h.unit.team != me.team) k++;
					if(k >= ahead().size() && bestScore > 900) return;
				}
			}
			if(bestScore < 900) { ZigZag z = new ZigZag(); z.w = w; }
			while(!timeUp() && bestScore < 900) { World.Unit t = pick(); attempt(aim(bump(gauss(6), between(me.x, t.x), between(0.8, 4)), t)); }
		}

		/** Column by column over the board: which free gaps connect, and which chain of them passes the most enemies? */
		private List<double[]> plan(double margin)
		{
			final int cols = (int)((World.XMAX-me.x)/World.G)-1, rows = World.H;
			if(cols < 12) return null;
			int[][] lo = new int[cols][], hi = new int[cols][];
			List<World.Unit> ts = ahead();
			for(int c=0; c<cols; c++)
			{
				int[] a = new int[64], b = new int[64]; int k = 0, start = -1;
				double x = me.x+c*World.G;
				for(int j=0; j<=rows; j++)
				{
					double y = (j-rows/2)*World.G;
					boolean free = j > 3 && j < rows-3 && w.clearance(x, y) > (c < 8 ? 0 : margin);
					if(free && start < 0) start = j;
					if(!free && start >= 0) { if(k < 64) { a[k] = start; b[k++] = j-1; } start = -1; }
				}
				lo[c] = Arrays.copyOf(a, k); hi[c] = Arrays.copyOf(b, k);
			}
			int[][] val = new int[cols][], next = new int[cols][];
			for(int c=cols-1; c>=0; c--)
			{
				val[c] = new int[lo[c].length]; next[c] = new int[lo[c].length];
				for(int k=0; k<lo[c].length; k++)
				{
					int gain = 0, bestV = 0; next[c][k] = -1;
					for(World.Unit u : ts) { int j = row(u.y); if(col(u) == c && j >= lo[c][k]-3 && j <= hi[c][k]+3) gain++; }
					if(c+1 < cols) for(int q=0; q<lo[c+1].length; q++)
						if(lo[c+1][q] <= hi[c][k] && hi[c+1][q] >= lo[c][k] && val[c+1][q] > bestV) { bestV = val[c+1][q]; next[c][k] = q; }
					val[c][k] = gain+bestV;
				}
			}
			int k = -1, j0 = row(me.y);
			for(int q=0; q<lo[0].length; q++) if(j0 >= lo[0][q]-4 && j0 <= hi[0][q]+4) k = q;
			if(k < 0 || val[0][k] == 0) return null;
			int[] gap = new int[cols]; Arrays.fill(gap, -1);
			for(int c=0; c<cols && k>=0; c++) { gap[c] = k; k = next[c][k]; }
			int last = 0;
			List<double[]> must = new ArrayList<double[]>();		// column, row
			for(World.Unit u : ts)
			{
				int c = col(u), j = row(u.y);
				if(c >= cols || gap[c] < 0 || j < lo[c][gap[c]]-3 || j > hi[c][gap[c]]+3) continue;
				if(!must.isEmpty() && c-must.get(must.size()-1)[0] < 2) c = (int)must.get(must.size()-1)[0]+2;
				must.add(new double[]{c, j}); last = c;
			}
			List<double[]> path = new ArrayList<double[]>();
			double ac = 0, aj = j0;
			path.add(new double[]{me.x, me.y});
			for(double[] m : must)
			{
				int guard = 0;
				while(!clear(ac, aj, m[0], m[1], lo, hi, gap) && guard++ < 400)
				{
					double bc = -1, bj = 0;
					for(int c=(int)Math.min(m[0]-1, cols-1); c>ac && bc<0; c -= c-ac > 40 ? 5 : 1)
					{
						if(gap[c] < 0) continue;
						int a = lo[c][gap[c]], b = hi[c][gap[c]];
						double span = b-a, off = r.nextDouble();
						for(int q=0; q<7; q++)
						{
							double j = q == 0 ? Math.max(a+2, Math.min(b-2, m[1])) : a+span*((q+off)%7)/7;
							if(clear(ac, aj, c, j, lo, hi, gap)) { bc = c; bj = j; break; }
						}
					}
					if(bc < 0) return null;
					ac = bc; aj = bj;
					path.add(new double[]{me.x+ac*World.G, (aj-rows/2)*World.G});
				}
				if(guard >= 400) return null;
				ac = m[0]; aj = m[1];
				path.add(new double[]{me.x+ac*World.G, (aj-rows/2)*World.G});
			}
			return path;
		}

		private int col(World.Unit u) { return (int)Math.round((u.x-me.x)/World.G); }
		private int row(double y) { return (int)Math.round(y/World.G)+World.H/2; }

		private boolean clear(double ac, double aj, double bc, double bj, int[][] lo, int[][] hi, int[] gap)
		{
			double dj = (bj-aj)/(bc-ac), lim = 10;
			for(int c=(int)ac; c<=bc; c++)
			{
				if(gap[c] < 0) return false;
				double a = aj+dj*(Math.max(ac, c-0.5)-ac), b = aj+dj*(Math.min(bc, c+0.5)-ac);
				int tol = c < 8 || c > bc-4 || c < ac+4 ? 4 : 0;		// soldiers may stand close to a rock
				if(Math.min(a, b) < lo[c][gap[c]]-tol || Math.max(a, b) > hi[c][gap[c]]+tol) return false;
				double x = me.x+c*World.G;
				for(World.Unit f : friends)
				{
					double y0 = (Math.min(a, b)-World.H/2)*World.G, y1 = (Math.max(a, b)-World.H/2)*World.G;
					if(Math.abs(f.x-x) < lim*World.G && f.y > y0-lim*World.G && f.y < y1+lim*World.G) return false;
				}
			}
			return true;
		}
	}

	/** Evolves a small network in which every single number is made of named constants: pi, e, phi, rho, ... */
	static final class Irrational extends Brain
	{
		private static double[] values; private static String[] names;

		private static synchronized void build()
		{
			if(values != null) return;
			final List<Double> v = new ArrayList<Double>(); final List<String> s = new ArrayList<String>();
			String[] n = {"pi", "e", "phi", "silver", "rho", "psi", "tau", "zeta", "gamma", "delta", "omega"};
			double[] c = new double[n.length];
			for(int i=0; i<n.length; i++) c[i] = i == 0 ? Math.PI : i == 1 ? Math.E : PolishNotationFunction.constant(n[i]);
			for(int i=0; i<n.length; i++)
			{
				v.add(c[i]); s.add(n[i]);
				for(int j=0; j<n.length; j++)
				{
					if(i == j) continue;
					v.add(c[i]/c[j]); s.add("(" + n[i] + "/" + n[j] + ")");
					v.add(c[i]*c[j]); s.add("(" + n[i] + "*" + n[j] + ")");
					v.add(c[i]-c[j]); s.add("(" + n[i] + "-" + n[j] + ")");
					for(int k=0; k<n.length; k++)
					{
						if(k == j) continue;
						v.add((c[i]-c[j])/c[k]); s.add("((" + n[i] + "-" + n[j] + ")/" + n[k] + ")");
						v.add((c[i]-c[j])/(c[k]*c[k])); s.add("((" + n[i] + "-" + n[j] + ")/(" + n[k] + "*" + n[k] + "))");
						v.add((c[i]-c[j])*c[k]); s.add("((" + n[i] + "-" + n[j] + ")*" + n[k] + ")");
					}
				}
			}
			Integer[] o = new Integer[v.size()];
			for(int i=0; i<o.length; i++) o[i] = i;
			Arrays.sort(o, new Comparator<Integer>() { public int compare(Integer a, Integer b) { return v.get(a).compareTo(v.get(b)); } });
			double[] vs = new double[o.length]; names = new String[o.length];
			for(int i=0; i<o.length; i++) { vs[i] = v.get(o[i]); names[i] = s.get(o[i]); }
			values = vs;
		}

		static String named(double v)
		{
			int i = Arrays.binarySearch(values, v);
			if(i < 0) i = -i-1;
			if(i >= values.length) i = values.length-1;
			if(i > 0 && v-values[i-1] < values[i]-v) i--;
			return names[i];
		}

		void search()
		{
			build();
			while(!timeUp() && !perfect())
			{
				final World.Unit t = pick();
				final boolean two = r.nextInt(3) > 0;
				climb(new Writer() { public String write(double[] g)
				{
					String s = named(g[0]) + "*sin(" + named(g[1]) + "*x+" + named(g[2]) + ")";
					if(two) s += "+" + named(g[3]) + "*sin(" + named(g[4]) + "*x+" + named(g[5]) + ")";
					double m = slope(s, t.x, t.y);
					return named(m) + "*x+" + s;
				} }, new double[]{gauss(4), between(0.1, 0.9), gauss(3), gauss(2), between(0.1, 1.5), gauss(3)},
				new double[]{1, 0.1, 0.5, 0.7, 0.15, 0.5}, 60, true);
			}
		}
	}

	/** Simple graphs only. Weighs each shot against each possible reply and solves the game. */
	static final class GameTheory extends Brain
	{
		private double bonus;
		boolean seesShields() { return true; }
		double style(Flight f) { return bonus; }

		private boolean sees(World.Unit a, World.Unit b)
		{
			double d = Math.hypot(a.x-b.x, a.y-b.y);
			for(double s=0.6; s<d-0.5; s+=0.15) if(w.blocked(a.x+(b.x-a.x)*s/d, a.y+(b.y-a.y)*s/d)) return false;
			return true;
		}

		void search() throws MalformedFunction
		{
			List<String> shots = new ArrayList<String>();
			List<double[]> pay = new ArrayList<double[]>();
			int n = foes.size();
			double[] threat = new double[n];		// how many of us each enemy can hit straight away
			for(int j=0; j<n; j++)
			{
				if(sees(foes.get(j), me)) threat[j] += 1.5;
				for(World.Unit f : friends) if(sees(foes.get(j), f)) threat[j] += 1;
			}
			World plain = w.inMode(0);
			for(World.Unit t : foes) for(int q=-16; q<=16 && !timeUp(); q++)
			{
				double c = Math.signum(q)*q*q*0.0016;
				String s = q == 0 ? "" : num(c) + "*" + shift("x", me.x) + "*" + shift("x", t.x);
				s = aim(s, t, 0);
				tries++;
				Flight f = Flight.fly(Shot.parse(s), plain, 0, Flight.COARSE);
				double v = score(f)/1000;
				if(v < -0.7 && shots.size() > 8) continue;
				double charges = f.hits.isEmpty() ? 0.3*f.usedShields.size() : 0;		// a parry charge spent on a harmless shot
				double[] row = new double[n];
				for(int j=0; j<n; j++)
				{
					boolean dead = false;
					for(Flight.Hit h : f.hits) if(h.unit == foes.get(j)) dead = true;
					row[j] = v + charges - (dead ? 0 : 0.5*threat[j]);
				}
				shots.add(s); pay.add(row);
			}
			int m = shots.size();
			if(m == 0) return;
			double[] mine = new double[m], theirs = new double[n];
			int[] played = new int[m];
			int i = 0;
			for(int it=0; it<600; it++)		// fictitious play towards the equilibrium
			{
				played[i]++;
				int j = 0;
				for(int k=0; k<n; k++) { theirs[k] += pay.get(i)[k]; if(theirs[k] < theirs[j]) j = k; }
				for(int k=0; k<m; k++) { mine[k] += pay.get(k)[j]; if(mine[k] > mine[i]) i = k; }
			}
			for(int k=0; k<m; k++) { bonus = played[k]; if(played[k] > 0) attempt(shots.get(k)); }
			for(int k=0; k<m && bestScore < 900; k++) { bonus = 0; attempt(shots.get(k)); }
		}
	}

	/** A high frequency carrier wave, modulated in amplitude and frequency, that sweeps across the field. */
	static final class Beam extends Brain
	{
		void search()
		{
			while(!timeUp() && !(perfect() && tries > 200))
			{
				final World.Unit t = pick();
				climb(new Writer() { public String write(double[] g)
				{
					double a = Math.min(2.4, 0.5+Math.abs(g[0])), c = Math.min(9/a, 4+Math.abs(g[1]));
					String s = num(a) + "*(1+" + num(0.5*Math.sin(g[2])) + "*sin(" + num(g[3]) + "*x))*sin(" + num(c) + "*x+" + num(1.5*Math.sin(g[4])) + "*sin(" + num(g[5]) + "*x))";
					if(Math.abs(g[6]) > 1) s += "+" + bump(g[6], g[7], 2+Math.abs(g[8]));
					return aim(s, t, 0);
				} }, new double[]{gauss(0.8), gauss(6), gauss(2), between(0.1, 1.2), gauss(2), between(0.1, 1), gauss(5), between(me.x, t.x), gauss(3)},
				new double[]{0.2, 1, 0.5, 0.1, 0.5, 0.1, 1.5, 2, 1}, 40, true);
			}
		}
	}

	/** A spiking network in the spirit of the fruit fly's escape reflex: looming rocks trigger a vault. Not the real connectome. */
	static final class Fly extends Brain
	{
		static final int EYES = 12;

		void search()
		{
			while(!timeUp() && !perfect())
			{
				World.Unit t = pick();
				double[] loom = new double[2*EYES];		// how much rock each facet sees above and below the straight line
				for(int i=0; i<EYES; i++)
				{
					double u = (i+0.5)/EYES, x = me.x+u*(t.x-me.x), y = me.y+u*(t.y-me.y);
					for(int k=0; k<16; k++) { if(w.blocked(x, y+k*0.4)) loom[2*i] += 1.0/(2+k); if(w.blocked(x, y-k*0.4)) loom[2*i+1] += 1.0/(2+k); }
				}
				double[] syn = new double[2*EYES*2];
				for(int i=0; i<syn.length; i++) syn[i] = between(0.2, 1.4);
				double reward = -1e18;
				double side = r.nextBoolean() ? 1 : -1;
				for(int trial=0; trial<60 && !timeUp() && !perfect(); trial++)
				{
					double[] s = syn.clone();
					for(int i=0; i<s.length; i++) s[i] = Math.max(0, s[i]+gauss(0.25));
					if(r.nextInt(10) == 0) side = -side;
					String f = "";
					for(int half=0; half<2; half++)
					{
						int up = spikes(loom, s, half, 1), down = spikes(loom, s, half, 0);
						double lift = (up-down)*0.35 + side*(up+down)*0.12 + gauss(1.2);
						f = sum(f, bump(lift, me.x+(t.x-me.x)*(half == 0 ? 0.3 : 0.7)+gauss(1.5), Math.max(0.8, (t.x-me.x)*between(0.1, 0.24))));
					}
					double v = attempt(aim(f, t));
					if(v > reward) { reward = v; syn = s; }		// dopamine
				}
			}
		}

		/** Leaky integrate-and-fire neuron, 100 ms. Rock below the line excites "up", rock above it excites "down". */
		private int spikes(double[] loom, double[] s, int half, int up)
		{
			double in = 0, v = 0;
			for(int i=half*EYES/2; i<(half+1)*EYES/2; i++) in += loom[2*i+up]*s[2*(2*i+up)+half];
			int n = 0;
			for(int ms=0; ms<100; ms++) { v += 0.12*(in*1.1+gauss(0.4)-v*0.35); if(v > 1) { v = 0; n++; } }
			return n;
		}
	}

	/** Places poles and zeros, and adapts them with an evolution strategy. */
	static final class PoleZero extends Brain
	{
		void search()
		{
			final int P = 7;
			while(!timeUp() && !perfect())
			{
				final World.Unit t = pick();
				double[] mu = {gauss(5), between(me.x, t.x), between(me.x, t.x), 1.5, between(me.x, t.x), 1.5, between(me.x, t.x)};
				double[] sd = {4, 4, 4, 1, 4, 1, 4};
				for(int gen=0; gen<8 && !timeUp() && !perfect(); gen++)
				{
					final int N = 16;
					double[][] z = new double[N][P];
					final double[] f = new double[N];
					Integer[] o = new Integer[N];
					for(int i=0; i<N && !timeUp(); i++)
					{
						for(int d=0; d<P; d++) z[i][d] = i%2 == 0 ? r.nextGaussian() : -z[i-1][d];		// mirrored sampling
						double[] g = new double[P];
						for(int d=0; d<P; d++) g[d] = mu[d]+sd[d]*z[i][d];
						f[i] = attempt(write(g, t));
						o[i] = i;
					}
					if(o[N-1] == null) return;
					Arrays.sort(o, new Comparator<Integer>() { public int compare(Integer a, Integer b) { return Double.compare(f[b], f[a]); } });
					for(int d=0; d<P; d++)
					{
						double g = 0;
						for(int k=0; k<N/4; k++) g += z[o[k]][d]/(N/4);
						mu[d] += sd[d]*g; sd[d] *= 0.85;
					}
				}
			}
		}

		private String write(double[] g, World.Unit t)
		{
			double q1 = 0.6+g[3]*g[3], q2 = 0.6+g[5]*g[5];		// poles sit at p +- i*sqrt(q), off the real axis
			String s = num(g[0]) + "*(" + shift("x", g[1]) + "*" + shift("x", g[6]) + ")/((" + shift("x", g[2]) + "^2+" + num(q1) + ")*(" + shift("x", g[4]) + "^2+" + num(q2) + ")/" + num(q1+q2+2) + ")";
			return aim(s, t);
		}
	}
}
