package Graphwar;

import java.util.Locale;

/** Expression tree compiled from the game's own parser. Faster to evaluate, and it can be differentiated. */
final class Expr
{
	final int op;
	final double val;
	final Expr a, b;

	private Expr(int op, double val, Expr a, Expr b) { this.op = op; this.val = val; this.a = a; this.b = b; }

	private static int pos;

	static synchronized Expr parse(String s) throws MalformedFunction
	{
		FunctionToken[] t = new PolishNotationFunction(s).getTokens();
		pos = 0;
		return build(t);
	}

	private static Expr build(FunctionToken[] t) throws MalformedFunction
	{
		if(pos >= t.length) throw new MalformedFunction();
		FunctionToken k = t[pos++];
		int type = k.getType();
		if(type == FunctionToken.VALUE) return num(((ValueToken)k).getValue());
		if(type >= FunctionToken.VARIABLE1 && type <= FunctionToken.VARIABLE3) return new Expr(type, 0, null, null);
		Expr a = build(t);
		if(type == FunctionToken.SUBTRACT && a.isNum()) return num(-a.val);
		if(type <= FunctionToken.POW && type != FunctionToken.SUBTRACT) 
		{
			Expr b = build(t);
			return type == FunctionToken.ADD && a.is(0) ? b : new Expr(type, 0, a, b);
		}
		return new Expr(type, 0, a, null);
	}

	double eval(double x) { return eval(x, 0, 0); }

	double eval(double x, double y, double dy)
	{
		switch(op)
		{
			case FunctionToken.VARIABLE1: return x;
			case FunctionToken.VARIABLE2: return y;
			case FunctionToken.VARIABLE3: return dy;
			case FunctionToken.VALUE: return val;
			case FunctionToken.ADD: return a.eval(x,y,dy) + b.eval(x,y,dy);
			case FunctionToken.SUBTRACT: return -a.eval(x,y,dy);
			case FunctionToken.MULTIPLY: return a.eval(x,y,dy) * b.eval(x,y,dy);
			case FunctionToken.DIVIDE: return a.eval(x,y,dy) / b.eval(x,y,dy);
			case FunctionToken.POW:
				if(b.op == FunctionToken.VALUE && b.val == 2) { double v = a.eval(x,y,dy); return v*v; }
				if(a.op == FunctionToken.VALUE && a.val == Math.E) return Math.exp(b.eval(x,y,dy));
				return Math.pow(a.eval(x,y,dy), b.eval(x,y,dy));
			case FunctionToken.SQRT: return Math.sqrt(a.eval(x,y,dy));
			case FunctionToken.LOG: return Math.log10(a.eval(x,y,dy));
			case FunctionToken.LN: return Math.log(a.eval(x,y,dy));
			case FunctionToken.ABS: return Math.abs(a.eval(x,y,dy));
			case FunctionToken.SIN: return Math.sin(a.eval(x,y,dy));
			case FunctionToken.COS: return Math.cos(a.eval(x,y,dy));
			case FunctionToken.TAN: return Math.tan(a.eval(x,y,dy));
		}
		return Double.NaN;
	}

	static Expr num(double v) { return new Expr(FunctionToken.VALUE, v, null, null); }
	private boolean is(double v) { return op == FunctionToken.VALUE && val == v; }
	private boolean isNum() { return op == FunctionToken.VALUE; }

	private static Expr add(Expr a, Expr b)
	{
		if(a.is(0)) return b;
		if(b.is(0)) return a;
		if(a.isNum() && b.isNum()) return num(a.val + b.val);
		return new Expr(FunctionToken.ADD, 0, a, b);
	}
	private static Expr mul(Expr a, Expr b)
	{
		if(a.is(0) || b.is(0)) return num(0);
		if(a.is(1)) return b;
		if(b.is(1)) return a;
		if(a.isNum() && b.isNum()) return num(a.val * b.val);
		if(b.isNum()) return mul(b, a);
		if(a.isNum() && b.op == FunctionToken.MULTIPLY && b.a.isNum()) return mul(num(a.val*b.a.val), b.b);
		return new Expr(FunctionToken.MULTIPLY, 0, a, b);
	}
	private static Expr neg(Expr a) { return a.isNum() ? num(-a.val) : mul(num(-1), a); }
	private static Expr div(Expr a, Expr b)
	{
		if(a.is(0)) return num(0);
		if(b.isNum()) return mul(num(1/b.val), a);
		return new Expr(FunctionToken.DIVIDE, 0, a, b);
	}
	private static Expr pow(Expr a, Expr b)
	{
		if(b.is(1)) return a;
		if(b.is(0)) return num(1);
		return new Expr(FunctionToken.POW, 0, a, b);
	}
	private static Expr fn(int op, Expr a) { return new Expr(op, 0, a, null); }

	/** Derivative with respect to x. */
	Expr diff()
	{
		if(op == FunctionToken.VARIABLE1) return num(1);
		if(a == null) return num(0);
		Expr da = a.diff();
		switch(op)
		{
			case FunctionToken.ADD: return add(da, b.diff());
			case FunctionToken.SUBTRACT: return neg(da);
			case FunctionToken.MULTIPLY: return add(mul(da, b), mul(a, b.diff()));
			case FunctionToken.DIVIDE:
			{
				Expr db = b.diff();
				if(db.is(0)) return div(da, b);
				return div(add(mul(da, b), neg(mul(a, db))), pow(b, num(2)));
			}
			case FunctionToken.POW:
				if(b.isNum()) return mul(mul(b, pow(a, num(b.val-1))), da);
				if(a.isNum()) return mul(mul(num(Math.log(a.val)), this), b.diff());
				return mul(this, add(mul(b.diff(), fn(FunctionToken.LN, a)), div(mul(b, da), a)));
			case FunctionToken.SQRT: return div(da, mul(num(2), this));
			case FunctionToken.LOG: return div(da, mul(num(Math.log(10)), a));
			case FunctionToken.LN: return div(da, a);
			case FunctionToken.ABS: return mul(div(a, this), da);
			case FunctionToken.SIN: return mul(fn(FunctionToken.COS, a), da);
			case FunctionToken.COS: return mul(num(-1), mul(fn(FunctionToken.SIN, a), da));
			case FunctionToken.TAN: return div(da, pow(fn(FunctionToken.COS, a), num(2)));
		}
		return num(0);
	}

	/** Replaces |u| by sqrt(u^2+eps) so that corners can be differentiated. */
	Expr smooth(double eps)
	{
		if(a == null) return this;
		Expr na = a.smooth(eps), nb = b == null ? null : b.smooth(eps);
		if(op == FunctionToken.ABS) return fn(FunctionToken.SQRT, add(pow(na, num(2)), num(eps)));
		return new Expr(op, 0, na, nb);
	}

	static String fmt(double v)
	{
		if(v == Math.E) return "e";
		if(v == Math.PI) return "pi";
		for(int i=0; i<PolishNotationFunction.CONSTANTS.length; i++)
			if(v == PolishNotationFunction.CONSTANTS[i]) return PolishNotationFunction.CONSTANT_NAMES[i];
			else if(v == -PolishNotationFunction.CONSTANTS[i]) return "(-" + PolishNotationFunction.CONSTANT_NAMES[i] + ")";
		if(v == -Math.PI || v == -Math.E) return v == -Math.E ? "(-e)" : "(-pi)";
		String s = String.format(Locale.US, Math.abs(v) < 0.01 ? "%.8f" : "%.5f", v);
		if(s.indexOf('.') >= 0) { s = s.replaceAll("0+$", ""); if(s.endsWith(".")) s = s.substring(0, s.length()-1); }
		if(s.equals("-0")) s = "0";
		return s.startsWith("-") ? "(" + s + ")" : s;
	}

	public String toString()
	{
		switch(op)
		{
			case FunctionToken.VARIABLE1: return "x";
			case FunctionToken.VARIABLE2: return "y";
			case FunctionToken.VARIABLE3: return "y'";
			case FunctionToken.VALUE: return fmt(val);
			case FunctionToken.ADD: return a + "+" + b;
			case FunctionToken.SUBTRACT: return "(-" + wrap(a) + ")";
			case FunctionToken.MULTIPLY: return prod(a) + "*" + prod(b);
			case FunctionToken.DIVIDE: return wrap(a) + "/" + wrap(b);
			case FunctionToken.POW: return wrap(a) + "^" + wrap(b);
			case FunctionToken.SQRT: return "sqrt(" + a + ")";
			case FunctionToken.LOG: return "log(" + a + ")";
			case FunctionToken.LN: return "ln(" + a + ")";
			case FunctionToken.ABS: return "abs(" + a + ")";
			case FunctionToken.SIN: return "sin(" + a + ")";
			case FunctionToken.COS: return "cos(" + a + ")";
			default: return "tan(" + a + ")";
		}
	}
	private static String prod(Expr e) { return e.op == FunctionToken.MULTIPLY ? e.toString() : wrap(e); }
	private static String wrap(Expr e)
	{
		String s = e.toString();
		boolean atom = e.a == null || (e.op >= FunctionToken.SQRT && e.op <= FunctionToken.LN);
		return atom ? s : "(" + s + ")";
	}
}
