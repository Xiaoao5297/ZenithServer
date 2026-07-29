package com.xiaoao5297.zenith_server.activity;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.ScaleGestureDetector;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.amrdeveloper.codeview.CodeView;

import com.xiaoao5297.zenith_server.R;

import com.xiaoao5297.zenith_server.utils.ConfigProvider;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
public class EditorActivity extends AppCompatActivity
{
	private String filePath;
	private CodeView codeView;
	private String originalText="";
	private float currentTextSize=14;
	private ScaleGestureDetector scaleDetector;

	private static final int C_STRING =0xFFCE9178;
	private static final int C_COMMENT=0xFF6A9955;
	private static final int C_NUMBER =0xFFB5CEA8;
	private static final int C_KEYWORD=0xFF569CD6;

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		filePath=getIntent().getStringExtra("path");
		if(filePath==null)
		{
			Toast.makeText(this,"文件路径为空",Toast.LENGTH_SHORT).show();
			finish();
			return;
		}
		File file=new File(filePath);
		setTitle(file.getName());

		String ext=filePath.contains(".")?filePath.substring(filePath.lastIndexOf('.')+1).toLowerCase():"";

		codeView=new CodeView(this);
		currentTextSize=ConfigProvider.getInt("EditorFontSize",14);
		codeView.setTextSize(currentTextSize);
		codeView.setGravity(android.view.Gravity.TOP);
		codeView.setBackgroundColor(0xFF1B1B1F);
		codeView.setTextColor(0xFFF7F7F7);
		codeView.setEnableLineNumber(true);
		codeView.setLineNumberTextSize(12);
		codeView.setLineNumberTextColor(0xFFFFFFFF);

		scaleDetector=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener()
		{
			@Override
			public boolean onScale(ScaleGestureDetector detector)
			{
				currentTextSize*=detector.getScaleFactor();
				if(currentTextSize<8) currentTextSize=8;
				if(currentTextSize>40) currentTextSize=40;
				codeView.setTextSize(currentTextSize);
				ConfigProvider.set("EditorFontSize",(int)currentTextSize);
				return true;
			}
		});
		codeView.setOnTouchListener((v,event)->{scaleDetector.onTouchEvent(event);return false;});

		setContentView(codeView);

		setupSyntax(ext);
		String fontFile=ConfigProvider.getString("EditorFont","default");
		if(!"default".equals(fontFile))
		{
			try
			{
				codeView.setTypeface(android.graphics.Typeface.createFromAsset(getAssets(),"fonts/"+fontFile));
			}
			catch(Exception ignored){}
		}
		loadFile();
	}

	private void setupSyntax(String ext)
	{
		codeView.resetSyntaxPatternList();
		addPat("(\"[^\"]*\")|('[^']*')",C_STRING);
		addPat("\\b\\d+(\\.\\d+)?\\b",C_NUMBER);
		if("php".equals(ext))
		{
			addPat("//[^\n]*|#.*",C_COMMENT);
			addPat("/\\*[^*]*\\*+(?:[^/*][^*]*\\*+)*/",C_COMMENT);
			addPat("\\b(abstract|and|array|as|break|callable|case|catch|class|clone|const|continue|declare|default|die|do|echo|else|elseif|empty|enddeclare|endfor|endforeach|endif|endswitch|endwhile|eval|exit|extends|final|finally|fn|for|foreach|function|global|goto|if|implements|include|include_once|instanceof|insteadof|interface|isset|list|match|namespace|new|or|print|private|protected|public|readonly|require|require_once|return|static|switch|throw|trait|try|unset|use|var|while|xor|yield|true|false|null|void|int|float|bool|string|array|object|self|parent)\\b",C_KEYWORD);
		}
		else if("java".equals(ext))
		{
			addPat("//[^\n]*",C_COMMENT);
			addPat("/\\*[^*]*\\*+(?:[^/*][^*]*\\*+)*/",C_COMMENT);
			addPat("\\b(abstract|assert|boolean|break|byte|case|catch|char|class|const|continue|default|do|double|else|enum|extends|final|finally|float|for|goto|if|implements|import|instanceof|int|interface|long|native|new|package|private|protected|public|return|short|static|strictfp|super|switch|synchronized|this|throw|throws|transient|try|void|volatile|while|true|false|null|var|String|Integer|Boolean|Float|Double|Long|Short|Byte|Character|Object|List|Map|Set|ArrayList|HashMap|HashSet|Exception|RuntimeException|Throwable|System)\\b",C_KEYWORD);
		}
		else if("json".equals(ext))
		{
			addPat("\\b(true|false|null)\\b",C_KEYWORD);
		}
		else if("xml".equals(ext)||"html".equals(ext))
		{
			addPat("<!--[^>]*-->",C_COMMENT);
			addPat("&\\w+;",C_KEYWORD);
		}
		else if("ini".equals(ext)||"properties".equals(ext))
		{
			addPat("^[\\w.]+(?=\\s*=)",C_KEYWORD);
			addPat("#.*|;.*",C_COMMENT);
		}
		else if("yml".equals(ext)||"yaml".equals(ext))
		{
			addPat("^\\w+(?=\\s*:)",C_KEYWORD);
			addPat("#.*",C_COMMENT);
		}
		else if("js".equals(ext))
		{
			addPat("//[^\n]*",C_COMMENT);
			addPat("/\\*[^*]*\\*+(?:[^/*][^*]*\\*+)*/",C_COMMENT);
			addPat("\\b(function|var|let|const|if|else|for|while|do|switch|case|break|continue|return|new|this|typeof|instanceof|try|catch|finally|throw|class|extends|import|export|default|async|await|yield|true|false|null|undefined|NaN|Infinity)\\b",C_KEYWORD);
		}
		else if("c".equals(ext)||"h".equals(ext))
		{
			addPat("//[^\n]*",C_COMMENT);
			addPat("/\\*[^*]*\\*+(?:[^/*][^*]*\\*+)*/",C_COMMENT);
			addPat("\\b(auto|break|case|char|const|continue|default|do|double|else|enum|extern|float|for|goto|if|int|long|register|return|short|signed|sizeof|static|struct|switch|typedef|union|unsigned|void|volatile|while|printf|scanf|malloc|calloc|realloc|free|NULL|include|define|ifdef|ifndef|endif|defined)\\b",C_KEYWORD);
		}
		else if("py".equals(ext))
		{
			addPat("#[^\n]*",C_COMMENT);
			addPat("\"\"\"[^\"]*\"\"\"|'''[^']*'''",C_COMMENT);
			addPat("\\b(False|None|True|and|as|assert|async|await|break|class|continue|def|del|elif|else|except|finally|for|from|global|if|import|in|is|lambda|nonlocal|not|or|pass|raise|return|try|while|with|yield|print|range|len|int|float|str|list|dict|set|tuple|bool|self|__init__|__str__|__repr__)\\b",C_KEYWORD);
		}
	}

	private void addPat(String regex,int color)
	{
		codeView.addSyntaxPattern(Pattern.compile(regex),color);
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu)
	{
		getMenuInflater().inflate(R.menu.editor,menu);
		return true;
	}

	@Override
	public boolean onOptionsItemSelected(MenuItem item)
	{
		int id=item.getItemId();
		if(id==R.id.menu_save){saveFile();return true;}
		if(id==R.id.menu_find){showFindDialog();return true;}
		return super.onOptionsItemSelected(item);
	}

	@Override
	public void onBackPressed()
	{
		String currentText=codeView.getText().toString();
		if(!currentText.equals(originalText))
		{
			new AlertDialog.Builder(this)
				.setTitle("文件尚未保存")
				.setMessage("文件内容已修改，是否保存？")
				.setPositiveButton("保存",(d,w)->{saveFile();super.onBackPressed();})
				.setNeutralButton("不保存",(d,w)->{super.onBackPressed();})
				.setNegativeButton("取消",null)
				.show();
		}
		else super.onBackPressed();
	}

	private void loadFile()
	{
		try
		{
			File file=new File(filePath);
			BufferedReader br=new BufferedReader(new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8));
			StringBuilder sb=new StringBuilder();
			String line;
			while((line=br.readLine())!=null){sb.append(line).append("\n");}
			br.close();
			originalText=sb.toString();
			codeView.setText(originalText);
		}
		catch(Exception e){codeView.setText("加载失败: "+e.getMessage());}
	}

	private void saveFile()
	{
		try
		{
			String text=codeView.getText().toString();
			FileOutputStream fos=new FileOutputStream(filePath);
			fos.write(text.getBytes(StandardCharsets.UTF_8));
			fos.close();
			originalText=text;
			Toast.makeText(this,"保存成功",Toast.LENGTH_SHORT).show();
		}
		catch(Exception e){Toast.makeText(this,"保存失败: "+e.getMessage(),Toast.LENGTH_SHORT).show();}
	}

	private void showFindDialog()
	{
		android.widget.EditText input=new android.widget.EditText(this);
		input.setHint("输入查找内容");
		new AlertDialog.Builder(this)
			.setTitle("查找")
			.setView(input)
			.setPositiveButton("查找",(d,w)->{
				String text=codeView.getText().toString();
				String kw=input.getText().toString();
				int idx=text.indexOf(kw);
				if(idx>=0){codeView.setSelection(idx,idx+kw.length());codeView.requestFocus();}
				else Toast.makeText(this,"未找到",Toast.LENGTH_SHORT).show();
			})
			.setNegativeButton("取消",null)
			.show();
	}
}
