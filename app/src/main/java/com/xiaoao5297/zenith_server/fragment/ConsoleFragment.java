package com.xiaoao5297.zenith_server.fragment;

import android.content.ClipboardManager;
import android.content.*;
import android.graphics.Typeface;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;

import androidx.fragment.app.Fragment;

import com.xiaoao5297.zenith_server.utils.ConfigProvider;

import com.xiaoao5297.zenith_server.R;

import com.xiaoao5297.zenith_server.activity.*;
import com.xiaoao5297.zenith_server.utils.*;

import static com.xiaoao5297.zenith_server.activity.MainActivity.*;

public class ConsoleFragment extends Fragment implements Handler.Callback
{
	public MainActivity main=null;
	private SharedPreferences.OnSharedPreferenceChangeListener prefListener;
	
	private static final int MESSAGE_APPEND=1, MESSAGE_UPDATE_LINE=2;
	
	public static Handler logUpdateHandler=null;
	public static CharSequence currentLine="";
	public static SpannableStringBuilder currentLog=new SpannableStringBuilder();
	private static final Object logLock=new Object();

	public static String getLogText()
	{
		synchronized(logLock) { return currentLog.toString(); }
	}
	
	public Button button_command=null;
	public TextView label_log=null, label_current=null;
	public EditText edit_command=null;
	public ScrollView scroll_log=null;
	
	public ClipboardManager clipboardManager = null;
	
	public ConsoleFragment()
	{
		
	}
	
	@Override
	public void onAttach(Context context)
	{
		if(!(context instanceof MainActivity))
		{
			throw new RuntimeException("Invalid activity attach event.");
		}
		main=(MainActivity)context;
		super.onAttach(context);
	}
	
	@Override
	public void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
	}
	
	@Override
	public View onCreateView(LayoutInflater inflater,ViewGroup container,Bundle savedInstanceState)
	{
		return inflater.inflate(R.layout.fragment_console,container,false);
	}
	
	@Override
	public void onStart()
	{
		super.onStart();
		
		logUpdateHandler=new Handler(this);
		
		label_log=main.findViewById(R.id.label_log);
		label_current=main.findViewById(R.id.label_current);
		edit_command=main.findViewById(R.id.edit_command);
		
		prefListener=new SharedPreferences.OnSharedPreferenceChangeListener()
		{
			@Override
			public void onSharedPreferenceChanged(SharedPreferences sp,String key)
			{
				if("ConsoleFontSize".equals(key))
				{
					int size=sp.getInt(key,16);
					if(label_log!=null) label_log.setTextSize(size);
					if(label_current!=null) label_current.setTextSize(size);
				}
				else if("ConsoleFont".equals(key))
				{
					applyFont();
				}
				else if("ConsoleWrap".equals(key))
				{
					applyWrapMode();
				}
			}
		};
		main.getSharedPreferences("config",0).registerOnSharedPreferenceChangeListener(prefListener);
		edit_command.setOnKeyListener(new View.OnKeyListener()
		{
			@Override
			public boolean onKey(View p1,int keyCode,KeyEvent p3)
			{
				if(keyCode==KeyEvent.KEYCODE_ENTER)
				{
					sendCommand();
					return true;
				}
				return false;
			}
		});
		scroll_log=main.findViewById(R.id.logScrollView);
		button_command=main.findViewById(R.id.button_send);
		button_command.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View arg0)
			{
				sendCommand();
			}
		});
		
		label_log.setTextSize(ConfigProvider.getInt("ConsoleFontSize",16));
		label_current.setTextSize(ConfigProvider.getInt("ConsoleFontSize",16));
		
		applyFont();

		synchronized(logLock)
		{
			label_log.setText(currentLog);
			label_current.setText(currentLine);
		}
		
		applyWrapMode();
		
		clipboardManager = (ClipboardManager)main.getSystemService(Context.CLIPBOARD_SERVICE);
	}
	
	@Override
	public void onResume()
	{
		super.onResume();
		scrollToBottom();
	}
	
	@Override
	public void onStop()
	{
		if(prefListener!=null && main!=null)
		{
			main.getSharedPreferences("config",0).unregisterOnSharedPreferenceChangeListener(prefListener);
			prefListener=null;
		}
		logUpdateHandler=null;
		super.onStop();
	}

	private void applyFont()
	{
		if(label_log==null || label_current==null) return;
		String fontFile=ConfigProvider.getString("ConsoleFont","default");
		if("default".equals(fontFile))
		{
			label_log.setTypeface(Typeface.DEFAULT);
			label_current.setTypeface(Typeface.DEFAULT);
		}
		else
		{
			try
			{
				Typeface tf=Typeface.createFromAsset(main.getAssets(),"fonts/"+fontFile);
				label_log.setTypeface(tf);
				label_current.setTypeface(tf);
				edit_command.setTypeface(tf);
			}
			catch(Exception ignored)
			{
			}
		}
	}
	
	@Override
	public boolean handleMessage(Message msg)
	{
		switch(msg.arg1)
		{
		case MESSAGE_APPEND:
			label_log.append((CharSequence)msg.obj);
			label_log.post(new Runnable()
			{
				@Override
				public void run()
				{
					scrollToBottom();
				}
			});
			break;
		case MESSAGE_UPDATE_LINE:
			synchronized(logLock) { label_current.setText(currentLine); }
			break;
		}
		return true;
	}
	
	public void scrollToBottom()
	{
		int count=scroll_log.getChildCount();
		if(count==0) return;
		scroll_log.smoothScrollBy(0,scroll_log.getChildAt(count - 1).getBottom());
	}
	
	private void sendCommand()
	{
		logLine("> " + edit_command.getText());
		ServerUtils.writeCommand(edit_command.getText().toString());
		edit_command.setText("");
	}
	
	public static void postAppend(CharSequence data)
	{
		if(logUpdateHandler!=null)
		{
			Message msg=new Message();
			msg.arg1=MESSAGE_APPEND;
			msg.obj=data;
			logUpdateHandler.sendMessage(msg);
		}
	}
	
	public static void postNewLine()
	{
		if(logUpdateHandler!=null)
		{
			Message msg=new Message();
			msg.arg1=MESSAGE_UPDATE_LINE;
			logUpdateHandler.sendMessage(msg);
		}
	}
	
	public static void clearLog()
	{
		synchronized(logLock)
		{
			currentLog=new android.text.SpannableStringBuilder();
			currentLine="";
		}
	}
	
	public void applyWrapMode()
	{
		if(label_log==null || label_current==null) return;
		String mode=ConfigProvider.getString("ConsoleWrap","wrap");
		label_log.setSingleLine(false);
		label_current.setSingleLine(false);
		label_log.setMaxLines(Integer.MAX_VALUE);
		label_current.setMaxLines(Integer.MAX_VALUE);
		int screenW=getResources().getDisplayMetrics().widthPixels;
		int pad=(int)(20*getResources().getDisplayMetrics().density);
		if("nowrap".equals(mode))
		{
			label_log.setWidth(screenW*3);
			label_current.setWidth(screenW*3);
		}
		else
		{
			label_log.setWidth(screenW-pad);
			label_current.setWidth(screenW-pad);
		}

	}
	
	public static void logLine(String line)
	{
		synchronized(logLock)
		{
			if(!currentLine.equals(""))
			{
				currentLog.append(ansiMode ? Html.fromHtml("<br />") : "\n").append(currentLine);
				postAppend(ansiMode ? Html.fromHtml("<br />") : "\n");
				postAppend(currentLine);
			}
			if(ansiMode)
			{
				int index;
				while((index=line.indexOf("\u001b[1G"))!=-1)
				{
					line=line.substring(index + 4);
				}
				line=TerminalColorConverter.control2html(line.replace("&","&amp;")
					.replace("<","&lt;")
					.replace(">","&gt;")
					.replace(" ","&nbsp;")
					.replace("\u001b[1G","")
					.replace("\u001b[K",""));
			}
			currentLine=ansiMode ? Html.fromHtml(line) : line;
		}
		postNewLine();
	}
}
