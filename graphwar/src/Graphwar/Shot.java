package Graphwar;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A fired equation. Besides the original f(x) this understands:
 *   x(t)=..; y(t)=..              parametric, t from 0 to 10 (add z(t)= to fly over rocks, w(t)= for 4D)
 *   x(n)=..; y(n)=..              separate dots, n = 0,1,2,... (z(n)= also allowed)
 *   left = right                  the level curve through the soldier
 *   left < right                  a region: connected to the soldier, under 4% of the board, touching no rock
 *   web: x,y>x,y; x,y>x,y         a branching network that starts at the soldier
 *   trefoil(a,b): y=f(x)          a line on a bent board (mobius, torus, klein, gyroid, trefoil)
 *   menger(k): y=f(x)             a wave on a board folded k times (menger, mandelbox, mandelbulb)
 *   y=f(x); tau=g(x)              a shot that lands in turn tau
 *   roll(angle,power)             the soldier himself rolls like a billiard ball; power from 0 to 1
 *   parry                         recharges the soldier's parry field
 */
final class Shot
{
	static final int EXPLICIT=0, PARAM=1, DOTS=2, LOCUS=3, REGION=4, WEB=5, MANIFOLD=6, FRACTAL=7, TIME=8, ROLL=9, PARRY=10;
	static final int MAX_LENGTH = 6000;		// once encoded; the server drops a client that sends more than 8192

	int kind;
	Expr fx, fy, fz, fw, f, tau;
	String surface;
	double p1, p2;
	List<double[]> edges;

	private static final Pattern SURFACE = Pattern.compile("(mobius|torus|klein|gyroid|trefoil)\\(([-0-9.]+),([-0-9.]+)\\):y=(.+)");
	private static final Pattern FOLD = Pattern.compile("(menger|mandelbox|mandelbulb)\\(([1-5])\\):y=(.+)");
	private static final Pattern WORDS = Pattern.compile("sqrt|silver|gamma|delta|omega|zeta|tan|tau|tg|sin|sen|ln|[a-z]");

	static boolean isSpecial(String s)
	{
		String c = clean(s);
		return !c.startsWith("y=") && !c.startsWith("y'=") && !c.startsWith("y''=") && (c.indexOf('=') >= 0 || c.indexOf('<') >= 0 || c.indexOf('>') >= 0
				|| c.startsWith("roll(") || c.startsWith("parry") || c.startsWith("web:")) || c.indexOf(';') >= 0;
	}

	private static String clean(String s) { return s.toLowerCase().replaceAll("\\s", "").replace("\u03c4", "tau"); }

	static String stripLeft(String s)
	{
		String c = clean(s);
		return c.startsWith("y=") || c.startsWith("y'=") || c.startsWith("y''=") ? c.substring(c.indexOf('=')+1) : s;
	}

	/** Rewrites an expression in t or n so that the normal parser reads it. */
	private static Expr in(String e, String var) throws MalformedFunction
	{
		Matcher m = WORDS.matcher(e);
		StringBuffer b = new StringBuffer();
		while(m.find()) m.appendReplacement(b, m.group().equals(var) ? "x" : m.group());
		m.appendTail(b);
		return Expr.parse(b.toString());
	}

	static Shot parse(String str) throws MalformedFunction
	{
		Shot s = new Shot();
		if(!isSpecial(str)) { s.f = Expr.parse(stripLeft(str)); return s; }
		String c = clean(str);
		try
		{
			if(c.startsWith("parry")) { s.kind = PARRY; return s; }
			if(c.startsWith("roll("))
			{
				s.kind = ROLL;
				String[] v = c.substring(5, c.lastIndexOf(')')).split(",");
				s.p1 = Expr.parse(v[0]).eval(0);
				s.p2 = v.length > 1 ? Math.max(0.02, Math.min(1, Double.parseDouble(v[1]))) : 1;
				if(Double.isNaN(s.p2)) throw new MalformedFunction();
				if(Double.isNaN(s.p1) || Double.isInfinite(s.p1)) throw new MalformedFunction();
				return s;
			}
			if(c.startsWith("web:"))
			{
				s.kind = WEB;
				s.edges = new ArrayList<double[]>();
				for(String e : c.substring(4).split(";"))
				{
					if(e.isEmpty()) continue;
					String[] v = e.split("[,>]");
					s.edges.add(new double[]{Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2]), Double.parseDouble(v[3])});
				}
				if(s.edges.isEmpty() || s.edges.size() > 200) throw new MalformedFunction();
				return s;
			}
			Matcher m = SURFACE.matcher(c);
			if(m.matches())
			{
				s.kind = MANIFOLD; s.surface = m.group(1);
				s.p1 = Double.parseDouble(m.group(2)); s.p2 = Double.parseDouble(m.group(3));
				s.f = Expr.parse(m.group(4));
				return s;
			}
			m = FOLD.matcher(c);
			if(m.matches())
			{
				s.kind = FRACTAL; s.surface = m.group(1); s.p1 = Integer.parseInt(m.group(2));
				s.f = Expr.parse(m.group(3));
				return s;
			}
			if(c.indexOf(';') >= 0)
			{
				boolean dots = c.indexOf("(n)=") >= 0;
				for(String part : c.split(";"))
				{
					if(part.isEmpty()) continue;
					int i = part.indexOf('=');
					if(i < 0) throw new MalformedFunction();
					String l = part.substring(0, i), r = part.substring(i+1);
					if(l.equals("y")) s.f = Expr.parse(r);
					else if(l.equals("tau")) s.tau = Expr.parse(r);
					else
					{
						Expr e = in(r, dots ? "n" : "t");
						if(l.equals(dots ? "x(n)" : "x(t)")) s.fx = e;
						else if(l.equals(dots ? "y(n)" : "y(t)")) s.fy = e;
						else if(l.equals(dots ? "z(n)" : "z(t)")) s.fz = e;
						else if(l.equals(dots ? "w(n)" : "w(t)")) s.fw = e;
						else throw new MalformedFunction();
					}
				}
				if(s.f != null && s.tau != null) { s.kind = TIME; return s; }
				if(s.fx == null || s.fy == null) throw new MalformedFunction();
				s.kind = dots ? DOTS : PARAM;
				return s;
			}
			int i = c.indexOf('<'), j = c.indexOf('>');
			if(i >= 0 || j >= 0)
			{
				s.kind = REGION;
				int k = Math.max(i, j);
				String l = c.substring(0, k), r = c.substring(k+1);
				if(r.startsWith("=")) r = r.substring(1);
				s.fx = Expr.parse(i >= 0 ? l : r); s.fy = Expr.parse(i >= 0 ? r : l);
				return s;
			}
			i = c.indexOf('=');
			s.kind = LOCUS;
			s.fx = Expr.parse(c.substring(0, i)); s.fy = Expr.parse(c.substring(i+1));
			return s;
		}
		catch(MalformedFunction e) { throw e; }
		catch(RuntimeException e) { throw new MalformedFunction(); }
	}
}
