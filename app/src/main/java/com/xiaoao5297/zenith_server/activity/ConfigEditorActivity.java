package com.xiaoao5297.zenith_server.activity;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.xiaoao5297.zenith_server.R;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class ConfigEditorActivity extends AppCompatActivity
{
	private String filePath;
	private List<ConfigEntry> entries=new ArrayList<>();

	private static class ConfigEntry
	{
		String key, value, description, rawLine;
		boolean isBool;
		int lineIndex;
	}

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		filePath=getIntent().getStringExtra("path");
		if(filePath==null){Toast.makeText(this,"路径为空",Toast.LENGTH_SHORT).show();finish();return;}

		File file=new File(filePath);
		setTitle("编辑: "+file.getName());

		LinearLayout root=new LinearLayout(this);
		root.setOrientation(LinearLayout.VERTICAL);
		root.setBackgroundColor(0xFF1B1B1F);

		ScrollView scroll=new ScrollView(this);
		LinearLayout form=new LinearLayout(this);
		form.setOrientation(LinearLayout.VERTICAL);
		form.setPadding(20,20,20,20);

		parseFile(file);
		for(int i=0;i<entries.size();i++)
		{
			ConfigEntry entry=entries.get(i);
			LinearLayout row=new LinearLayout(this);
			row.setOrientation(LinearLayout.VERTICAL);
			row.setPadding(10,10,10,10);
			row.setBackgroundColor(0xFF2D2D30);
			row.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
			((LinearLayout.LayoutParams)row.getLayoutParams()).setMargins(0,0,0,8);

			TextView label=new TextView(this);
			label.setText(entry.key);
			label.setTextColor(0xFFFFFFFF);
			label.setTextSize(15);
			row.addView(label);

			if(entry.description!=null)
			{
				TextView desc=new TextView(this);
				desc.setText(entry.description);
				desc.setTextColor(0xFFAAAAAA);
				desc.setTextSize(12);
				desc.setPadding(0,2,0,6);
				row.addView(desc);
			}

			if(entry.isBool)
			{
				final Switch sw=new Switch(this);
				sw.setChecked("true".equals(entry.value)||"on".equals(entry.value));
				sw.setText(sw.isChecked()?"true":"false");
				sw.setOnCheckedChangeListener((buttonView,isChecked)->{
					sw.setText(isChecked?"true":"false");
					entry.value=isChecked?"true":"false";
				});
				sw.setOnLongClickListener(v->{
					final EditText input=new EditText(ConfigEditorActivity.this);
					input.setInputType(InputType.TYPE_CLASS_TEXT);
					input.setText(entry.value);
					new AlertDialog.Builder(ConfigEditorActivity.this)
						.setTitle("输入值")
						.setView(input)
						.setPositiveButton("确定",(d,w)->{
							String val=input.getText().toString().trim();
							entry.value=val;
							sw.setChecked("true".equals(val)||"on".equals(val));
							sw.setText(val);
						})
						.setNegativeButton("取消",null)
						.show();
					return true;
				});
				row.addView(sw);
			}
			else
			{
				final EditText input=new EditText(this);
				input.setText(entry.value);
				input.setTextColor(0xFFCCCCCC);
				input.setBackgroundColor(0xFF1B1B1F);
				input.setPadding(8,8,8,8);
				input.addTextChangedListener(new android.text.TextWatcher()
				{
					public void afterTextChanged(android.text.Editable s){}
					public void beforeTextChanged(CharSequence s,int st,int c,int a){}
					public void onTextChanged(CharSequence s,int st,int b,int c){entry.value=s.toString();}
				});
				row.addView(input);
				entry.lineIndex=i;
				entry.rawLine=entry.key+": "+entry.value;
			}

			form.addView(row);
		}

		scroll.addView(form);
		root.addView(scroll);
		setContentView(root);
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu)
	{
		MenuItem saveItem=menu.add(0,1,0,"保存");
		saveItem.setIcon(R.drawable.ic_save);
		saveItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
		MenuItem textItem=menu.add(0,2,0,"文本编辑");
		textItem.setIcon(R.drawable.ic_edit);
		textItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
		return true;
	}

	@Override
	public boolean onOptionsItemSelected(MenuItem item)
	{
		int id=item.getItemId();
		if(id==1)
		{
			saveFile(new File(filePath));
			return true;
		}
		if(id==2)
		{
			Intent intent=new Intent(this,EditorActivity.class);
			intent.putExtra("path",filePath);
			startActivity(intent);
			finish();
			return true;
		}
		return super.onOptionsItemSelected(item);
	}

	private void parseFile(File file)
	{
		entries.clear();
		try
		{
			BufferedReader br=new BufferedReader(new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8));
			String line;
			String lastComment=null;
			int lineNum=0;
			while((line=br.readLine())!=null)
			{
				lineNum++;
				String trimmed=line.trim();
				if(trimmed.startsWith("#"))
				{
					String comment=trimmed.substring(1).trim();
					lastComment=lastComment==null?comment:lastComment+"\n"+comment;
					continue;
				}
				int colon=trimmed.indexOf(':');
				int eq=trimmed.indexOf('=');
				int sep=colon>=0?(eq>=0?Math.min(colon,eq):colon):eq;
				if(sep>0)
				{
					String key=trimmed.substring(0,sep).trim();
					String val=trimmed.substring(sep+1).trim();
					if(val.isEmpty()) { lastComment=null; continue; }
					ConfigEntry entry=new ConfigEntry();
					entry.key=key;
					entry.value=val;
					entry.description=lastComment;
					entry.isBool="true".equals(val)||"false".equals(val)||"on".equals(val)||"off".equals(val);
					entry.lineIndex=lineNum;
					entry.rawLine=line;
					entries.add(entry);
				}
				lastComment=null;
			}
			br.close();
		}
		catch(Exception e)
		{
			Toast.makeText(this,"解析失败: "+e.getMessage(),Toast.LENGTH_SHORT).show();
		}
	}

	private void saveFile(File file)
	{
		try
		{
			StringBuilder sb=new StringBuilder();
			BufferedReader br=new BufferedReader(new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8));
			String line;
			int entryIdx=0;
			while((line=br.readLine())!=null)
			{
				String trimmed=line.trim();
				if(trimmed.startsWith("#") || trimmed.isEmpty() || (!trimmed.contains(":")&&!trimmed.contains("=")))
				{
					sb.append(line).append("\n");
					continue;
				}
				if(entryIdx<entries.size())
				{
					ConfigEntry entry=entries.get(entryIdx);
					int sep=trimmed.indexOf(':');
					if(sep<0) sep=trimmed.indexOf('=');
					if(sep>0)
					{
						String key=trimmed.substring(0,sep).trim();
						if(key.equals(entry.key))
						{
							String indent=line.substring(0,line.indexOf(trimmed));
							sb.append(indent).append(entry.key).append(": ").append(entry.value).append("\n");
							entryIdx++;
							continue;
						}
					}
				}
				sb.append(line).append("\n");
			}
			br.close();
			while(entryIdx<entries.size())
			{
				ConfigEntry entry=entries.get(entryIdx);
				sb.append(entry.key).append(": ").append(entry.value).append("\n");
				entryIdx++;
			}

			FileOutputStream fos=new FileOutputStream(file);
			fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
			fos.flush();
			fos.getFD().sync();
			fos.close();
			Toast.makeText(this,"保存成功",Toast.LENGTH_SHORT).show();
			finish();
		}
		catch(Exception e)
		{
			Toast.makeText(this,"保存失败: "+e.getMessage(),Toast.LENGTH_SHORT).show();
		}
	}
}
